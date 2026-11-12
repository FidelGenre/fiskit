package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ConnectAuthorityUseCase;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.Settings;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.GenerateRequestCommand;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.ConnectionStep;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.ConnectionResult;
import com.invoicing.application.port.in.ConnectAuthorityUseCase.CertificateRequest;
import com.invoicing.application.port.out.AuthorityInvoicingPort.AuthorityPointOfSale;
import com.invoicing.application.port.out.CertificateRequestRepository.PendingRequest;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.presentation.rest.RequestLocale;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** Wizard to connect with the tax authority: certificate request, connection test and defaults. */
@RestController
@RequestMapping(path = "/internal/authority", produces = MediaType.APPLICATION_JSON_VALUE)
public class AuthorityController {

    private final ConnectAuthorityUseCase connect;

    public AuthorityController(ConnectAuthorityUseCase connect) {
        this.connect = connect;
    }

    @GetMapping("/settings")
    public SettingsResponse settings(@AuthenticationPrincipal DashboardSession session) {
        return SettingsResponse.from(connect.settings(session));
    }

    @PutMapping(path = "/settings/{environment}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public SettingsResponse save(@AuthenticationPrincipal DashboardSession session, @PathVariable String environment,
            @RequestBody SettingsRequest payload) {
        connect.saveDefaultPointOfSale(session, InternalDtos.parseEnvironment(environment), payload.defaultPointOfSale());
        return SettingsResponse.from(connect.settings(session));
    }

    /** The private key stays encrypted on the server; only the CSR is returned. */
    @PostMapping(path = "/certificate-requests", consumes = MediaType.APPLICATION_JSON_VALUE)
    public CsrResponse generateRequest(@AuthenticationPrincipal DashboardSession session, @RequestBody CsrRequest payload) {
        CertificateRequest request = connect.generateRequest(session, new GenerateRequestCommand(
                InternalDtos.parseEnvironment(payload.environment()), payload.cuit(), payload.companyName(), payload.alias()));
        return new CsrResponse(request.csrPem(), request.fileName());
    }

    /** Connects without a certificate: the company authorized the platform's CUIT in ARCA. */
    @PostMapping(path = "/delegation", consumes = MediaType.APPLICATION_JSON_VALUE)
    public InternalDtos.CredentialResponse delegate(@AuthenticationPrincipal DashboardSession session,
            @RequestBody DelegationRequest payload) {
        return InternalDtos.CredentialResponse.from(connect.connectByDelegation(session,
                InternalDtos.parseEnvironment(payload.environment()), payload.cuit()));
    }

    @PostMapping(path = "/connection-test", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ConnectionTestResponse test(@AuthenticationPrincipal DashboardSession session,
            @RequestBody ConnectionTestRequest payload, HttpServletRequest request) {
        return ConnectionTestResponse.from(connect.testConnection(session, InternalDtos.parseEnvironment(payload.environment())),
                RequestLocale.of(request));
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record SettingsRequest(Integer defaultPointOfSale) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CsrRequest(String environment, String cuit, String companyName, String alias) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CsrResponse(String csr, String filename) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ConnectionTestRequest(String environment) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record DelegationRequest(String environment, String cuit) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    /** @param delegateCuit CUIT to authorize in ARCA to connect without a certificate (production); null if unavailable */
    record SettingsResponse(DefaultPointOfSale defaultPointOfSale, List<PendingRequestResponse> pendingRequests,
            String delegateCuit, boolean platform) {

        static SettingsResponse from(Settings c) {
            return new SettingsResponse(
                    new DefaultPointOfSale(c.defaultPointsOfSale().get(Environment.TEST),
                            c.defaultPointsOfSale().get(Environment.LIVE)),
                    c.pendingRequests().stream().map(PendingRequestResponse::from).toList(),
                    c.delegateCuit() == null ? null : Long.toString(c.delegateCuit()), c.platform());
        }
    }

    record DefaultPointOfSale(Integer test, Integer live) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record PendingRequestResponse(String environment, String cuit, String alias, Instant createdAt, Instant expiresAt) {

        static PendingRequestResponse from(PendingRequest s) {
            return new PendingRequestResponse(InternalDtos.environmentCode(s.environment()), Long.toString(s.cuit()), s.alias(),
                    s.createdAt(), s.expiresAt());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ConnectionTestResponse(boolean ok, List<Step> steps, List<PointOfSale> pointsOfSale) {

        static ConnectionTestResponse from(ConnectionResult r, Locale locale) {
            return new ConnectionTestResponse(r.successful(), r.steps().stream().map(s -> Step.from(s, locale)).toList(),
                    r.pointsOfSale().stream().map(PointOfSale::from).toList());
        }
    }

    /** @param status ok, error or skipped */
    @JsonNaming(SnakeCaseStrategy.class)
    record Step(String key, String status, String detail, String authorityCode) {

        static Step from(ConnectionStep p, Locale locale) {
            String status = switch (p.status()) {
                case OK -> "ok";
                case ERROR -> "error";
                case SKIPPED -> "skipped";
            };
            return new Step(p.key(), status, p.detail() == null ? null : p.detail().in(locale), p.authorityCode());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record PointOfSale(int number, String emissionType, boolean blocked, LocalDate droppedOn, boolean enabled) {

        static PointOfSale from(AuthorityPointOfSale p) {
            return new PointOfSale(p.number(), p.emissionType() == null ? null : p.emissionType().toUpperCase(Locale.ROOT),
                    p.blocked(), p.dropped(), p.enabled());
        }
    }
}
