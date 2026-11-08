package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ConnectAuthorityUseCase;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageCredentialsUseCase.CredentialSummary;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.application.port.out.AuthoritySettingsRepository;
import com.invoicing.application.port.out.CredentialNotConfiguredException;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.CredentialRepository;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.AuthorityInvoicingPort;
import com.invoicing.application.port.out.AuthorityInvoicingPort.AuthorityPointOfSale;
import com.invoicing.application.port.out.CertificateRequestGeneratorPort;
import com.invoicing.application.port.out.CertificateRequestGeneratorPort.GeneratedRequest;
import com.invoicing.application.port.out.CertificateRequestRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.AccessTicket;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

public class ConnectAuthorityService implements ConnectAuthorityUseCase {

    /** Tiempo para tramitar el certificado; pasado ese plazo hay que generar otro pedido. */
    static final Duration REQUEST_VALIDITY = Duration.ofDays(30);

    private static final Pattern ALIAS = Pattern.compile("[A-Za-z0-9]{1,30}");
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CertificateRequestGeneratorPort generator;
    private final CertificateRequestRepository requests;
    private final AuthoritySettingsRepository settings;
    private final CredentialPort credentials;
    private final CredentialRepository summaries;
    private final AuthorityAuthenticationPort authentication;
    private final AuthorityInvoicingPort invoicing;
    private final Clock clock;

    public ConnectAuthorityService(CertificateRequestGeneratorPort generator, CertificateRequestRepository requests,
            AuthoritySettingsRepository settings, CredentialPort credentials, CredentialRepository summaries,
            AuthorityAuthenticationPort authentication, AuthorityInvoicingPort invoicing, Clock clock) {
        this.generator = generator;
        this.requests = requests;
        this.settings = settings;
        this.credentials = credentials;
        this.summaries = summaries;
        this.authentication = authentication;
        this.invoicing = invoicing;
        this.clock = clock;
    }

    @Override
    public CertificateRequest generateRequest(DashboardSession session, GenerateRequestCommand command) {
        Environment environment = environment(command.environment());
        long cuit = ManageCredentialsService.cuit(command.cuit());
        String companyName = command.companyName() == null ? "" : command.companyName().strip();
        if (companyName.isEmpty() || companyName.length() > 100 || companyName.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidDataException("company_name", "Escribí la razón social, de hasta 100 caracteres");
        }
        String alias = command.alias() == null ? "" : command.alias().strip();
        if (!ALIAS.matcher(alias).matches()) {
            throw new InvalidDataException("alias", "El alias lleva solo letras y números, sin espacios, hasta 30");
        }

        GeneratedRequest generated = generator.generate(cuit, companyName, alias);
        requests.save(session.tenantId(), environment, cuit, alias, generated.privateKeyPem(),
                clock.instant().plus(REQUEST_VALIDITY));
        return new CertificateRequest(new String(generated.csrPem(), StandardCharsets.US_ASCII),
                alias + "-" + cuit + ".csr");
    }

    @Override
    public ConnectionResult testConnection(DashboardSession session, Environment environment) {
        environment(environment);
        List<ConnectionStep> steps = new ArrayList<>();

        DecryptedCredential credential;
        try {
            credential = credentials.getActive(session.tenantId(), environment);
        } catch (CredentialNotConfiguredException e) {
            steps.add(error("certificate", "Todavía no subiste un certificado para " + name(environment) + ".", null));
            return failed(steps, "authentication", "invoicing");
        }
        steps.add(ok("certificate", description(session, credential)));

        AccessTicket ticket;
        try {
            ticket = authentication.getTicket(credential, AuthorityService.WSFE);
        } catch (AuthorityAuthenticationException e) {
            steps.add(error("authentication", message(e, environment), e.authorityCode()));
            return failed(steps, "invoicing");
        }
        steps.add(ok("authentication", "La autoridad fiscal aceptó el certificado y entregó el permiso de acceso."));

        List<AuthorityPointOfSale> points;
        try {
            points = invoicing.pointsOfSale(ticket, credential);
        } catch (AuthorityInvoicingException e) {
            steps.add(error("invoicing", message(e, credential.cuit()), code(e)));
            return new ConnectionResult(false, steps, List.of());
        }
        long enabled = points.stream().filter(AuthorityPointOfSale::enabled).count();
        if (enabled > 0) {
            steps.add(ok("invoicing", enabled == 1
                    ? "Hay 1 punto de venta habilitado para web services."
                    : "Hay " + enabled + " puntos de venta habilitados para web services."));
        } else if (environment == Environment.TEST) {
            steps.add(ok("invoicing",
                    "Facturación electrónica responde. En homologación podés usar cualquier punto de venta, por ejemplo el 1."));
        } else {
            steps.add(error("invoicing",
                    "No hay puntos de venta habilitados para web services. Creá uno en \"Administración de puntos de venta y domicilios\", eligiendo el sistema de facturación por web services.",
                    null));
            return new ConnectionResult(false, steps, points);
        }
        return new ConnectionResult(true, steps, points);
    }

    @Override
    public Settings settings(DashboardSession session) {
        Map<Environment, Integer> points = new EnumMap<>(Environment.class);
        for (Environment environment : Environment.values()) {
            settings.defaultPointOfSale(session.tenantId(), environment).ifPresent(p -> points.put(environment, p));
        }
        return new Settings(points, requests.pending(session.tenantId(), clock.instant()));
    }

    @Override
    public void saveDefaultPointOfSale(DashboardSession session, Environment environment, Integer pointOfSale) {
        environment(environment);
        if (pointOfSale != null && (pointOfSale < 1 || pointOfSale > 99_999)) {
            throw new InvalidDataException("default_point_of_sale", "El punto de venta debe estar entre 1 y 99999");
        }
        settings.saveDefaultPointOfSale(session.tenantId(), environment, pointOfSale);
    }

    @Override
    public Optional<Integer> defaultPointOfSale(java.util.UUID tenantId, Environment environment) {
        return settings.defaultPointOfSale(tenantId, environment);
    }

    private String description(DashboardSession session, DecryptedCredential credential) {
        Optional<Instant> expires = summaries.list(session.tenantId()).stream()
                .filter(c -> c.id().equals(credential.id()))
                .map(CredentialSummary::validUntil)
                .findFirst();
        String base = "Certificado del CUIT " + credential.cuit();
        return expires.map(v -> base + ", vence el " + DATE.format(LocalDate.ofInstant(v, ARGENTINA)) + ".").orElse(base + ".");
    }

    private static String message(AuthorityAuthenticationException e, Environment environment) {
        String code = e.authorityCode() == null ? "" : " (" + e.authorityCode() + ")";
        return switch (e.reason()) {
            case SERVICE_NOT_AUTHORIZED -> environment == Environment.TEST
                    ? "El certificado no tiene autorizado el servicio de facturación electrónica (wsfe). Autorizalo en WSASS, en \"Crear autorización a servicio\"."
                    : "El certificado no tiene autorizado el servicio de facturación electrónica (wsfe). Autorizalo en el Administrador de Relaciones de Clave Fiscal.";
            case INVALID_CREDENTIAL -> "cms.cert.untrusted".equals(e.authorityCode())
                    ? "La autoridad fiscal no reconoce el certificado (cms.cert.untrusted): no lo emitió ella para "
                            + name(environment) + ". Revisá que sea de " + name(environment) + " y no del otro ambiente."
                    : "La autoridad fiscal rechazó el certificado" + code
                    + ". Revisá que sea de " + name(environment) + " y que no esté vencido ni revocado.";
            case TICKET_ALREADY_ISSUED -> "La autoridad fiscal ya entregó un permiso vigente para este certificado a otro sistema. "
                    + "Usá un certificado exclusivo para este servicio, o probá de nuevo más tarde.";
            case REQUEST_REJECTED -> "La autoridad fiscal rechazó el pedido de acceso" + code + ". Probá de nuevo en unos minutos.";
            case AUTHORITY_UNAVAILABLE -> "La autoridad fiscal no respondió. Probá de nuevo en unos minutos.";
            case INVALID_RESPONSE -> "La autoridad fiscal respondió algo que no pudimos interpretar. Probá de nuevo en unos minutos.";
        };
    }

    private static String message(AuthorityInvoicingException e, long cuit) {
        return switch (e.reason()) {
            case AUTHENTICATION_REJECTED -> "La autoridad fiscal no deja operar con el CUIT " + cuit
                    + " con este certificado. Si el certificado es de otra persona, el CUIT tiene que delegarle el servicio wsfe.";
            case AUTHORITY_UNAVAILABLE -> "Facturación electrónica no respondió. Probá de nuevo en unos minutos.";
            default -> e.errors().isEmpty()
                    ? "Facturación electrónica rechazó la consulta. Probá de nuevo en unos minutos."
                    : "Facturación electrónica rechazó la consulta: " + e.errors().getFirst().message();
        };
    }

    private static String code(AuthorityInvoicingException e) {
        return e.errors().isEmpty() ? null : Integer.toString(e.errors().getFirst().code());
    }

    private static ConnectionResult failed(List<ConnectionStep> steps, String... skipped) {
        for (String key : skipped) {
            steps.add(new ConnectionStep(key, StepStatus.SKIPPED, null, null));
        }
        return new ConnectionResult(false, steps, List.of());
    }

    private static ConnectionStep ok(String key, String detail) {
        return new ConnectionStep(key, StepStatus.OK, detail, null);
    }

    private static ConnectionStep error(String key, String detail, String code) {
        return new ConnectionStep(key, StepStatus.ERROR, detail, code);
    }

    private static Environment environment(Environment environment) {
        if (environment == null) {
            throw new InvalidDataException("environment", "El ambiente debe ser test o live");
        }
        return environment;
    }

    private static String name(Environment environment) {
        return environment == Environment.LIVE ? "producción" : "homologación";
    }
}
