package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.AdminSession;
import com.invoicing.application.port.in.PlatformAdminUseCase;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminAction;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminCompany;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminProfile;
import com.invoicing.application.port.in.PlatformAdminUseCase.PlatformSummary;
import com.invoicing.application.port.in.PlatformAdminUseCase.StartedAdminSession;
import com.invoicing.application.port.in.RateLimitUseCase;
import com.invoicing.presentation.security.InternalTokenFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Platform admin panel. /internal/admin/auth/** only needs the internal token; the rest needs an admin
 * session (X-Admin-Session-Token header).
 */
@RestController
@RequestMapping(path = "/internal/admin", produces = MediaType.APPLICATION_JSON_VALUE)
public class AdminController {

    private final PlatformAdminUseCase platform;
    private final RateLimitUseCase limit;

    public AdminController(PlatformAdminUseCase platform, RateLimitUseCase limit) {
        this.platform = platform;
        this.limit = limit;
    }

    @PostMapping(path = "/auth/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AdminSessionResponse startSession(@RequestBody AccountController.LoginRequest payload,
            HttpServletRequest request) {
        limit.login(AccountController.clientIp(request)).require();
        return AdminSessionResponse.from(platform.startSession(payload.email(), payload.password()));
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void closeSession(
            @RequestHeader(name = InternalTokenFilter.HEADER_ADMIN_SESSION, required = false) String token) {
        platform.closeSession(token);
    }

    @GetMapping("/me")
    public AdminResponse me(@AuthenticationPrincipal AdminSession session) {
        return AdminResponse.from(platform.profile(session));
    }

    @GetMapping("/overview")
    public OverviewResponse summary() {
        PlatformSummary r = platform.summary();
        return new OverviewResponse(r.companies(), r.active(), r.suspended(), r.monthlyInvoices());
    }

    @GetMapping("/companies")
    public List<CompanyResponse> companies(@RequestParam(name = "q", required = false) String search) {
        return platform.companies(search).stream().map(CompanyResponse::from).toList();
    }

    @PostMapping(path = "/companies/{id}/suspend", consumes = MediaType.APPLICATION_JSON_VALUE)
    public CompanyResponse suspend(@AuthenticationPrincipal AdminSession session, @PathVariable UUID id,
            @RequestBody SuspendRequest payload) {
        return CompanyResponse.from(platform.suspend(session, id, payload.reason()));
    }

    @PostMapping("/companies/{id}/reactivate")
    public CompanyResponse reactivate(@AuthenticationPrincipal AdminSession session, @PathVariable UUID id) {
        return CompanyResponse.from(platform.reactivate(session, id));
    }

    @PostMapping(path = "/companies/{id}/plan", consumes = MediaType.APPLICATION_JSON_VALUE)
    public CompanyResponse changePlan(@AuthenticationPrincipal AdminSession session, @PathVariable UUID id,
            @RequestBody PlanRequest payload) {
        return CompanyResponse.from(platform.changePlan(session, id, payload.plan(), payload.customMonthlyQuota()));
    }

    /** The latest invoices of every company, for the live view. */
    @GetMapping("/invoices")
    public List<LiveInvoiceResponse> invoices() {
        return platform.recentInvoices().stream().map(LiveInvoiceResponse::from).toList();
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record LiveInvoiceResponse(java.util.UUID id, java.time.Instant createdAt, java.time.Instant updatedAt,
            java.util.UUID companyId, String companyName, String environment, String voucherType, int pointOfSale,
            Long number, String status, java.math.BigDecimal total, String origin, String error) {

        static LiveInvoiceResponse from(PlatformAdminUseCase.LiveInvoice i) {
            return new LiveInvoiceResponse(i.id(), i.createdAt(), i.updatedAt(), i.companyId(), i.companyName(),
                    i.environment().toLowerCase(java.util.Locale.ROOT),
                    com.invoicing.domain.invoice.VoucherKind.fromCode(i.voucherType()).name()
                            .toLowerCase(java.util.Locale.ROOT),
                    i.pointOfSale(), i.number(), i.status().toLowerCase(java.util.Locale.ROOT), i.total(), i.origin(),
                    i.error());
        }
    }

    @GetMapping("/activity")
    public List<ActivityResponse> activity() {
        return platform.activity().stream().map(ActivityResponse::from).toList();
    }

    record SuspendRequest(String reason) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record PlanRequest(String plan, Integer customMonthlyQuota) {
    }

    record AdminResponse(String id, String name, String email) {

        static AdminResponse from(AdminProfile p) {
            return new AdminResponse(p.id().toString(), p.name(), p.email());
        }
    }

    /** @param sessionToken returned only once */
    @JsonNaming(SnakeCaseStrategy.class)
    record AdminSessionResponse(String sessionToken, Instant expiresAt, AdminResponse admin) {

        static AdminSessionResponse from(StartedAdminSession s) {
            return new AdminSessionResponse(s.token(), s.expires(), AdminResponse.from(s.profile()));
        }
    }

    /** @param invoicesThisMonth live invoices authorized this month, across all companies */
    @JsonNaming(SnakeCaseStrategy.class)
    record OverviewResponse(long companies, long active, long suspended, long invoicesThisMonth) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CompanyResponse(String id, String name, String contactEmail, String status, Instant createdAt,
            String ownerName, String ownerEmail, boolean emailVerified, Instant lastLoginAt, long activeApiKeys,
            long invoicesThisMonth, long invoicesTotal, String plan, int monthlyQuota) {

        static CompanyResponse from(AdminCompany e) {
            return new CompanyResponse(e.id().toString(), e.name(), e.emailContact(),
                    e.status().code().toLowerCase(java.util.Locale.ROOT), e.created(), e.owner(), e.emailOwner(),
                    e.emailVerified(), e.lastLoginAt(), e.activeApiKeys(), e.monthlyInvoices(), e.totalInvoices(),
                    e.subscription().plan().code().toLowerCase(java.util.Locale.ROOT), e.subscription().monthlyQuota());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ActivityResponse(long id, String adminEmail, String action, String companyId, String companyName,
            String details, Instant createdAt) {

        static ActivityResponse from(AdminAction a) {
            return new ActivityResponse(a.id(), a.adminEmail(), a.action().toLowerCase(java.util.Locale.ROOT),
                    a.companyId() == null ? null : a.companyId().toString(), a.company(), a.detail(), a.date());
        }
    }
}
