package com.invoicing.application.usecase;

import com.invoicing.application.command.AdminSession;
import com.invoicing.application.port.in.AdminToolsUseCase;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageAccountUseCase;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminCompany;
import com.invoicing.application.port.in.PlatformAdminUseCase.CompanyStatus;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.port.out.AdminToolsRepository;
import com.invoicing.application.port.out.PlatformRepository;
import com.invoicing.application.port.out.UserRepository;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.message.Message;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The admin tools. Every change goes to the audit log, like the rest of the admin panel. */
public class AdminToolsService implements AdminToolsUseCase {

    private static final Logger log = LoggerFactory.getLogger(AdminToolsService.class);
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    static final String ACTION_RESEND_VERIFICATION = "RESEND_VERIFICATION";
    static final String ACTION_MARK_VERIFIED = "MARK_VERIFIED";
    static final String ACTION_PASSWORD_RESET = "SEND_PASSWORD_RESET";
    static final String ACTION_GRANT_PLAN = "GRANT_PLAN";
    static final String ACTION_DELETE = "DELETE_COMPANY";
    static final String ACTION_CLOSE = "CLOSE_COMPANY";

    private final AdminToolsRepository tools;
    private final PlatformRepository platform;
    private final UserRepository users;
    private final AccountNotifier notifier;
    private final Clock clock;

    public AdminToolsService(AdminToolsRepository tools, PlatformRepository platform, UserRepository users,
            AccountNotifier notifier, Clock clock) {
        this.tools = tools;
        this.platform = platform;
        this.users = users;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Override
    public CompanyDetail detail(UUID companyId) {
        AdminCompany company = company(companyId);
        return new CompanyDetail(company, tools.planGrantedUntil(companyId).orElse(null),
                tools.profile(companyId).orElse(null), tools.connections(companyId), tools.invoices(companyId, 20),
                tools.counts(companyId), tools.billing(companyId),
                tools.actions(companyId, 20),
                tools.hasTaxRecords(companyId) ? Removal.CLOSED : Removal.DELETED);
    }

    @Override
    public Funnel funnel(int days) {
        int window = Math.max(1, Math.min(days, 365));
        Instant from = LocalDate.now(clock.withZone(ARGENTINA)).minusDays(window - 1L).atStartOfDay(ARGENTINA)
                .toInstant();
        return tools.funnel(from, window, ARGENTINA);
    }

    @Override
    public BillingOverview billing() {
        return tools.billingOverview(monthStart(), 50);
    }

    @Override
    public SystemHealth system() {
        Instant now = clock.instant();
        return tools.system(now.minus(Duration.ofDays(7)), now.minus(Duration.ofHours(1)),
                now.plus(Duration.ofDays(30)), now.minus(Duration.ofDays(UNVERIFIED_DAYS)));
    }

    @Override
    public void resendVerification(AdminSession session, UUID companyId) {
        ManageAccountUseCase.Profile owner = owner(companyId);
        if (owner.emailVerified()) {
            throw new InvalidDataException("email", Message.of("admin.support.alreadyVerified"));
        }
        notifier.sendVerification(owner);
        platform.registerAction(session.adminId(), ACTION_RESEND_VERIFICATION, companyId, owner.email());
    }

    @Override
    public void markVerified(AdminSession session, UUID companyId) {
        ManageAccountUseCase.Profile owner = owner(companyId);
        if (tools.markVerified(owner.userId())) {
            platform.registerAction(session.adminId(), ACTION_MARK_VERIFIED, companyId, owner.email());
        }
    }

    @Override
    public void sendPasswordReset(AdminSession session, UUID companyId) {
        ManageAccountUseCase.Profile owner = owner(companyId);
        notifier.sendReset(owner);
        platform.registerAction(session.adminId(), ACTION_PASSWORD_RESET, companyId, owner.email());
    }

    @Override
    public AdminCompany grantPlan(AdminSession session, UUID companyId, String plan, LocalDate until) {
        Plan next;
        try {
            next = Plan.from(plan == null ? "" : plan.trim());
        } catch (IllegalArgumentException e) {
            throw new InvalidDataException("plan", Message.of("admin.plan.invalid"));
        }
        if (next != Plan.STARTER && next != Plan.PRO) {
            throw new InvalidDataException("plan", Message.of("admin.grant.paidPlan"));
        }
        LocalDate today = LocalDate.now(clock.withZone(ARGENTINA));
        if (until == null || !until.isAfter(today) || until.isAfter(today.plusYears(2))) {
            throw new InvalidDataException("until", Message.of("admin.grant.until"));
        }
        AdminCompany company = company(companyId);
        if (company.status() == CompanyStatus.CLOSED) {
            throw new InvalidDataException("plan", Message.of("admin.company.closed"));
        }
        // Until the end of that day, Argentina time
        tools.grantPlan(companyId, next, until.plusDays(1).atStartOfDay(ARGENTINA).toInstant());
        platform.registerAction(session.adminId(), ACTION_GRANT_PLAN, companyId,
                company.subscription().plan().code() + " -> " + next.code() + " until " + until);
        return company(companyId);
    }

    @Override
    public Removal remove(AdminSession session, UUID companyId, String confirmation) {
        AdminCompany company = company(companyId);
        if (confirmation == null || !confirmation.strip().equalsIgnoreCase(company.name().strip())) {
            throw new InvalidDataException("confirmation", Message.of("admin.remove.confirmation"));
        }
        if (tools.hasActiveSubscription(companyId)) {
            throw new InvalidDataException("confirmation", Message.of("admin.remove.subscription"));
        }
        String detail = company.name() + " · " + (company.emailOwner() == null ? "" : company.emailOwner());
        if (tools.hasTaxRecords(companyId)) {
            if (company.status() == CompanyStatus.CLOSED) {
                return Removal.CLOSED;
            }
            tools.close(companyId);
            platform.registerAction(session.adminId(), ACTION_CLOSE, companyId, detail);
            return Removal.CLOSED;
        }
        // Logged first, while the company still exists and its name can be kept with the entry
        platform.registerAction(session.adminId(), ACTION_DELETE, companyId, detail);
        tools.purge(companyId);
        return Removal.DELETED;
    }

    @Override
    public Housekeeping houseKeep() {
        Instant now = clock.instant();
        int deleted = 0;
        for (UUID company : tools.staleUnverified(now.minus(Duration.ofDays(UNVERIFIED_DAYS)))) {
            try {
                tools.purge(company);
                deleted++;
            } catch (RuntimeException e) {
                // It got tax records meanwhile, or something else holds it: it stays for the admin to decide
                log.warn("Could not delete the unverified company {}: {}", company, e.getMessage());
            }
        }
        int ended = tools.endGrants(now);
        if (deleted > 0 || ended > 0) {
            log.info("Housekeeping: {} unverified companies deleted, {} granted plans ended", deleted, ended);
        }
        return new Housekeeping(deleted, ended);
    }

    private AdminCompany company(UUID companyId) {
        return platform.company(companyId, monthStart())
                .orElseThrow(() -> new ResourceNotFoundException(Message.of("admin.company.notFound")));
    }

    private ManageAccountUseCase.Profile owner(UUID companyId) {
        AdminCompany company = company(companyId);
        if (company.status() == CompanyStatus.CLOSED) {
            throw new InvalidDataException("email", Message.of("admin.company.closed"));
        }
        return tools.owner(companyId).flatMap(users::profile)
                .orElseThrow(() -> new ResourceNotFoundException(Message.of("admin.company.notFound")));
    }

    private Instant monthStart() {
        return clock.instant().atZone(ARGENTINA).withDayOfMonth(1).toLocalDate().atStartOfDay(ARGENTINA).toInstant();
    }
}
