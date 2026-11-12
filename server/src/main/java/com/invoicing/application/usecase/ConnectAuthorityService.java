package com.invoicing.application.usecase;

import com.invoicing.domain.message.Message;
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
import com.invoicing.application.port.out.EmailOutboxPort;
import com.invoicing.application.port.out.UserRepository;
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

    /** Time to obtain the certificate; after that a new request must be generated. */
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
    private final EmailOutboxPort outbox;
    private final EmailTemplates templates;
    private final UserRepository users;
    private final String platformAdminEmail;
    private final Clock clock;

    public ConnectAuthorityService(CertificateRequestGeneratorPort generator, CertificateRequestRepository requests,
            AuthoritySettingsRepository settings, CredentialPort credentials, CredentialRepository summaries,
            AuthorityAuthenticationPort authentication, AuthorityInvoicingPort invoicing, EmailOutboxPort outbox,
            EmailTemplates templates, UserRepository users, String platformAdminEmail, Clock clock) {
        this.generator = generator;
        this.requests = requests;
        this.settings = settings;
        this.credentials = credentials;
        this.summaries = summaries;
        this.authentication = authentication;
        this.invoicing = invoicing;
        this.outbox = outbox;
        this.templates = templates;
        this.users = users;
        this.platformAdminEmail = platformAdminEmail;
        this.clock = clock;
    }

    @Override
    public CertificateRequest generateRequest(DashboardSession session, GenerateRequestCommand command) {
        Environment environment = environment(command.environment());
        long cuit = ManageCredentialsService.cuit(command.cuit());
        String companyName = command.companyName() == null ? "" : command.companyName().strip();
        if (companyName.isEmpty() || companyName.length() > 100 || companyName.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidDataException("company_name", Message.of("connect.companyName.invalid"));
        }
        String alias = command.alias() == null ? "" : command.alias().strip();
        if (!ALIAS.matcher(alias).matches()) {
            throw new InvalidDataException("alias", Message.of("connect.alias.invalid"));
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
            steps.add(error("certificate", Message.of("connect.certificate.missing", name(environment)), null));
            return failed(steps, "authentication", "invoicing");
        }
        steps.add(ok("certificate", credential.delegated()
                ? Message.of("connect.delegation.description", credential.cuit(), credential.signer().cuit())
                : description(session, credential)));

        AccessTicket ticket;
        try {
            // The person runs the test after changing something in ARCA: a permanent error is checked again
            ticket = authentication.getTicketAfterFix(credential, AuthorityService.WSFE);
        } catch (AuthorityAuthenticationException e) {
            steps.add(error("authentication", message(e, environment), e.authorityCode()));
            return failed(steps, "invoicing");
        }
        steps.add(ok("authentication", Message.of("connect.authentication.ok")));

        List<AuthorityPointOfSale> points;
        try {
            points = invoicing.pointsOfSale(ticket, credential);
        } catch (AuthorityInvoicingException e) {
            steps.add(error("invoicing", credential.delegated()
                    && e.reason() == AuthorityInvoicingException.Reason.AUTHENTICATION_REJECTED
                    ? Message.of("connect.delegation.notAuthorized", credential.cuit(), credential.signer().cuit())
                    : message(e, credential.cuit()), code(e)));
            return new ConnectionResult(false, steps, List.of());
        }
        long enabled = points.stream().filter(AuthorityPointOfSale::enabled).count();
        if (enabled > 0) {
            steps.add(ok("invoicing", enabled == 1
                    ? Message.of("connect.pointsOfSale.one")
                    : Message.of("connect.pointsOfSale.many", enabled)));
        } else if (environment == Environment.TEST) {
            steps.add(ok("invoicing",
                    Message.of("connect.pointsOfSale.testAny")));
        } else {
            steps.add(error("invoicing",
                    Message.of("connect.pointsOfSale.none"),
                    null));
            return new ConnectionResult(false, steps, points);
        }
        return new ConnectionResult(true, steps, points);
    }

    /** Only in production: ARCA's testing environment has no relations to delegate. */
    @Override
    public CredentialSummary connectByDelegation(DashboardSession session, Environment environment, String cuitText) {
        if (environment(environment) != Environment.LIVE) {
            throw new InvalidDataException("environment", Message.of("connect.delegation.liveOnly"));
        }
        long cuit = ManageCredentialsService.cuit(cuitText);
        long delegate = credentials.delegateCuit(environment)
                .orElseThrow(() -> new InvalidDataException("environment", Message.of("connect.delegation.unavailable")));
        if (cuit == delegate) {
            throw new InvalidDataException("cuit", Message.of("connect.delegation.ownCuit"));
        }
        CredentialSummary saved = summaries.registerDelegated(session.tenantId(), environment, cuit);
        // ARCA may ask the platform to accept each delegation and assign its certificate to the new CUIT
        if (platformAdminEmail != null && !platformAdminEmail.isBlank()) {
            String requester = users.profile(session.userId()).map(p -> p.email()).orElse("");
            outbox.enqueue(templates.delegationRequested(platformAdminEmail.strip(), cuit, requester));
        }
        return saved;
    }

    @Override
    public Settings settings(DashboardSession session) {
        Map<Environment, Integer> points = new EnumMap<>(Environment.class);
        for (Environment environment : Environment.values()) {
            settings.defaultPointOfSale(session.tenantId(), environment).ifPresent(p -> points.put(environment, p));
        }
        // The platform cannot authorize itself: it always connects with its own certificate
        Long delegate = credentials.isPlatform(session.tenantId()) ? null
                : credentials.delegateCuit(Environment.LIVE).orElse(null);
        return new Settings(points, requests.pending(session.tenantId(), clock.instant()), delegate);
    }

    @Override
    public void saveDefaultPointOfSale(DashboardSession session, Environment environment, Integer pointOfSale) {
        environment(environment);
        if (pointOfSale != null && (pointOfSale < 1 || pointOfSale > 99_999)) {
            throw new InvalidDataException("default_point_of_sale", Message.of("pointOfSale.range"));
        }
        settings.saveDefaultPointOfSale(session.tenantId(), environment, pointOfSale);
    }

    @Override
    public Optional<Integer> defaultPointOfSale(java.util.UUID tenantId, Environment environment) {
        return settings.defaultPointOfSale(tenantId, environment);
    }

    private Message description(DashboardSession session, DecryptedCredential credential) {
        Optional<Instant> expires = summaries.list(session.tenantId()).stream()
                .filter(c -> c.id().equals(credential.id()))
                .map(CredentialSummary::validUntil)
                .findFirst();
        return expires
                .map(v -> Message.of("connect.certificate.descriptionExpires", credential.cuit(),
                        DATE.format(LocalDate.ofInstant(v, ARGENTINA))))
                .orElse(Message.of("connect.certificate.description", credential.cuit()));
    }

    private static Message message(AuthorityAuthenticationException e, Environment environment) {
        String code = e.authorityCode() == null ? "" : " (" + e.authorityCode() + ")";
        return switch (e.reason()) {
            case SERVICE_NOT_AUTHORIZED -> Message.of(environment == Environment.TEST
                    ? "connect.serviceNotAuthorized.test" : "connect.serviceNotAuthorized.live");
            case INVALID_CREDENTIAL -> "cms.cert.untrusted".equals(e.authorityCode())
                    ? Message.of("connect.certificate.untrusted", name(environment))
                    : Message.of("connect.certificate.rejected", code, name(environment));
            case TICKET_ALREADY_ISSUED -> Message.of("connect.ticketAlreadyIssued");
            case REQUEST_REJECTED -> Message.of("connect.requestRejected", code);
            case AUTHORITY_UNAVAILABLE -> Message.of("connect.authorityUnavailable");
            case INVALID_RESPONSE -> Message.of("connect.authorityInvalidResponse");
        };
    }

    private static Message message(AuthorityInvoicingException e, long cuit) {
        return switch (e.reason()) {
            case AUTHENTICATION_REJECTED -> Message.of("connect.invoicing.cuitRejected", cuit);
            case AUTHORITY_UNAVAILABLE -> Message.of("connect.invoicing.unavailable");
            default -> e.errors().isEmpty()
                    ? Message.of("connect.invoicing.rejected")
                    : Message.of("connect.invoicing.rejectedWith", e.errors().getFirst().message());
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

    private static ConnectionStep ok(String key, Message detail) {
        return new ConnectionStep(key, StepStatus.OK, detail, null);
    }

    private static ConnectionStep error(String key, Message detail, String code) {
        return new ConnectionStep(key, StepStatus.ERROR, detail, code);
    }

    private static Environment environment(Environment environment) {
        if (environment == null) {
            throw new InvalidDataException("environment", Message.of("environment.invalid"));
        }
        return environment;
    }

    private static Message name(Environment environment) {
        return Message.of(environment == Environment.LIVE ? "environment.live" : "environment.test");
    }
}
