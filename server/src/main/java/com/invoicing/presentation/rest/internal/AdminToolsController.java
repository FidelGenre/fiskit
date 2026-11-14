package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.AdminSession;
import com.invoicing.application.port.in.AdminToolsUseCase;
import com.invoicing.application.port.in.AdminToolsUseCase.BillingOverview;
import com.invoicing.application.port.in.AdminToolsUseCase.CompanyDetail;
import com.invoicing.application.port.in.AdminToolsUseCase.Funnel;
import com.invoicing.application.port.in.AdminToolsUseCase.SystemHealth;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** The admin tools: a company's page, funnel, billing, system health, support actions and removal. */
@RestController
@RequestMapping(path = "/internal/admin", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminToolsController {

    private final AdminToolsUseCase tools;

    public AdminToolsController(AdminToolsUseCase tools) {
        this.tools = tools;
    }

    @GetMapping("/companies/{id}")
    public DetailResponse detail(@PathVariable UUID id) {
        return DetailResponse.from(tools.detail(id));
    }

    @GetMapping("/funnel")
    public FunnelResponse funnel(@RequestParam(name = "days", defaultValue = "30") int days) {
        return FunnelResponse.from(tools.funnel(days));
    }

    @GetMapping("/billing")
    public BillingResponse billing() {
        return BillingResponse.from(tools.billing());
    }

    @GetMapping("/system")
    public SystemResponse system() {
        return SystemResponse.from(tools.system());
    }

    @PostMapping("/companies/{id}/resend-verification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resendVerification(@AuthenticationPrincipal AdminSession session, @PathVariable UUID id) {
        tools.resendVerification(session, id);
    }

    @PostMapping("/companies/{id}/mark-verified")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markVerified(@AuthenticationPrincipal AdminSession session, @PathVariable UUID id) {
        tools.markVerified(session, id);
    }

    @PostMapping("/companies/{id}/password-reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void passwordReset(@AuthenticationPrincipal AdminSession session, @PathVariable UUID id) {
        tools.sendPasswordReset(session, id);
    }

    @PostMapping(path = "/companies/{id}/grant", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AdminController.CompanyResponse grant(@AuthenticationPrincipal AdminSession session,
            @PathVariable UUID id, @RequestBody GrantRequest payload) {
        return AdminController.CompanyResponse.from(tools.grantPlan(session, id, payload.plan(), payload.until()));
    }

    @PostMapping(path = "/companies/{id}/remove", consumes = MediaType.APPLICATION_JSON_VALUE)
    public RemovalResponse remove(@AuthenticationPrincipal AdminSession session, @PathVariable UUID id,
            @RequestBody RemoveRequest payload) {
        return new RemovalResponse(lower(tools.remove(session, id, payload.confirmation()).name()));
    }

    record GrantRequest(String plan, LocalDate until) {
    }

    record RemoveRequest(String confirmation) {
    }

    /** @param result deleted or closed */
    record RemovalResponse(String result) {
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record DetailResponse(AdminController.CompanyResponse company, Instant planGrantedUntil, ProfileResponse profile,
            List<ConnectionResponse> connections, List<AdminController.LiveInvoiceResponse> invoices,
            CountsResponse counts, SubscriptionResponse subscription, List<PaymentResponse> payments,
            List<OverageResponse> overages, List<AdminController.ActivityResponse> activity, String removal) {

        static DetailResponse from(CompanyDetail d) {
            return new DetailResponse(AdminController.CompanyResponse.from(d.company()), d.planGrantedUntil(),
                    d.profile() == null ? null : new ProfileResponse(d.profile().legalName(),
                            lower(d.profile().vatCondition()), d.profile().address(), d.profile().activityStart()),
                    d.connections().stream().map(c -> new ConnectionResponse(lower(c.environment()), lower(c.kind()),
                            lower(c.status()), c.validUntil(), c.createdAt())).toList(),
                    d.invoices().stream().map(AdminController.LiveInvoiceResponse::from).toList(),
                    new CountsResponse(d.counts().liveAuthorized(), d.counts().liveRejected(),
                            d.counts().testAuthorized(), d.counts().testRejected()),
                    d.billing().subscription() == null ? null : SubscriptionResponse.from(d.billing().subscription()),
                    d.billing().payments().stream().map(PaymentResponse::from).toList(),
                    d.billing().overages().stream().map(OverageResponse::from).toList(),
                    d.actions().stream().map(AdminController.ActivityResponse::from).toList(),
                    lower(d.removable().name()));
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ProfileResponse(String legalName, String vatCondition, String address, LocalDate activityStart) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ConnectionResponse(String environment, String kind, String status, Instant validUntil, Instant createdAt) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CountsResponse(long liveAuthorized, long liveRejected, long testAuthorized, long testRejected) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record SubscriptionResponse(String companyId, String companyName, String plan, String status, String payerEmail,
            Instant periodEnd, String planAtPeriodEnd, Instant createdAt) {

        static SubscriptionResponse from(AdminToolsUseCase.Subscription s) {
            return new SubscriptionResponse(s.companyId().toString(), s.company(), lower(s.plan()), lower(s.status()),
                    s.payerEmail(), s.periodEnd(), lower(s.planAtPeriodEnd()), s.createdAt());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record PaymentResponse(String id, String companyId, String companyName, String kind, String plan,
            BigDecimal amount, String status, Instant createdAt) {

        static PaymentResponse from(AdminToolsUseCase.Payment p) {
            return new PaymentResponse(p.id(), p.companyId().toString(), p.company(), lower(p.kind()), lower(p.plan()),
                    p.amount(), lower(p.status()), p.createdAt());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record OverageResponse(String companyId, String companyName, LocalDate period, int extraInvoices,
            BigDecimal amount, String status, Instant dueAt) {

        static OverageResponse from(AdminToolsUseCase.Overage o) {
            return new OverageResponse(o.companyId().toString(), o.company(), o.period(), o.extraInvoices(),
                    o.amount(), lower(o.status()), o.dueAt());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record GrantResponse(String companyId, String companyName, String plan, Instant until) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record BillingResponse(List<SubscriptionResponse> subscriptions, List<PaymentResponse> payments,
            List<OverageResponse> overages, List<GrantResponse> grants, BigDecimal collectedThisMonth) {

        static BillingResponse from(BillingOverview b) {
            return new BillingResponse(b.subscriptions().stream().map(SubscriptionResponse::from).toList(),
                    b.payments().stream().map(PaymentResponse::from).toList(),
                    b.overages().stream().map(OverageResponse::from).toList(),
                    b.grants().stream().map(g -> new GrantResponse(g.companyId().toString(), g.company(),
                            lower(g.plan()), g.until())).toList(),
                    b.collectedThisMonth());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record DayResponse(LocalDate day, long companies) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record FunnelResponse(int days, long signedUp, long verified, long connected, long testInvoice,
            long liveInvoice, long paying, List<DayResponse> daily) {

        static FunnelResponse from(Funnel f) {
            return new FunnelResponse(f.days(), f.signedUp(), f.verified(), f.connected(), f.testInvoice(),
                    f.liveInvoice(), f.paying(),
                    f.daily().stream().map(d -> new DayResponse(d.day(), d.companies())).toList());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record FailedEmailResponse(String recipient, String subject, String error, Instant createdAt) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CertificateResponse(String companyName, String environment, Instant validUntil) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record SystemResponse(long emailsPending, Instant oldestPending, long emailsFailed,
            List<FailedEmailResponse> failedEmails, long webhooksFailed, long invoicesStuck, long liveRejected,
            List<CertificateResponse> certificates, long unverifiedToDelete, int unverifiedDays) {

        static SystemResponse from(SystemHealth s) {
            return new SystemResponse(s.emailsPending(), s.oldestPending(), s.emailsFailed(),
                    s.failedEmails().stream().map(e -> new FailedEmailResponse(e.recipient(), e.subject(), e.error(),
                            e.createdAt())).toList(),
                    s.webhooksFailed(), s.invoicesStuck(), s.liveRejected(),
                    s.certificates().stream().map(c -> new CertificateResponse(c.companyName(),
                            lower(c.environment()), c.validUntil())).toList(),
                    s.unverifiedToDelete(), AdminToolsUseCase.UNVERIFIED_DAYS);
        }
    }
}
