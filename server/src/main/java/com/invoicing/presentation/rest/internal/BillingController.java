package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageBillingUseCase;
import com.invoicing.application.port.in.ManageBillingUseCase.BillingOverview;
import com.invoicing.application.port.in.ManageBillingUseCase.PlanChange;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.message.Message;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** The company's plan and its payments, for the dashboard. */
@RestController
@RequestMapping(path = "/internal/billing", produces = MediaType.APPLICATION_JSON_VALUE)
public class BillingController {

    private final ManageBillingUseCase billing;

    public BillingController(ManageBillingUseCase billing) {
        this.billing = billing;
    }

    @GetMapping
    public OverviewResponse overview(@AuthenticationPrincipal DashboardSession session) {
        return OverviewResponse.from(billing.overview(session));
    }

    @PostMapping(path = "/plan", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ChangeResponse changePlan(@AuthenticationPrincipal DashboardSession session,
            @RequestBody ChangeRequest payload) {
        Plan target;
        try {
            target = Plan.from(payload.plan() == null ? "" : payload.plan().strip());
        } catch (IllegalArgumentException e) {
            throw new InvalidDataException("plan", Message.of("admin.plan.invalid"));
        }
        PlanChange change = billing.changePlan(session, target, payload.payerEmail());
        return new ChangeResponse(change.checkoutUrl(), code(change.plan()), code(change.planAtPeriodEnd()));
    }

    /** Starts paying the extra invoices of a closed month ("2026-11"). */
    @PostMapping(path = "/overage", consumes = MediaType.APPLICATION_JSON_VALUE)
    public PayResponse payOverage(@AuthenticationPrincipal DashboardSession session,
            @RequestBody PayRequest payload) {
        LocalDate period;
        try {
            period = YearMonth.parse(payload.period() == null ? "" : payload.period().strip()).atDay(1);
        } catch (DateTimeParseException e) {
            throw new InvalidDataException("period", Message.of("billing.overage.notPending"));
        }
        return new PayResponse(billing.payOverage(session, period));
    }

    static String code(Plan plan) {
        return plan == null ? null : plan.code().toLowerCase(Locale.ROOT);
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ChangeRequest(String plan, String payerEmail) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ChangeResponse(String checkoutUrl, String plan, String planAtPeriodEnd) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record PayRequest(String period) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record PayResponse(String checkoutUrl) {
    }

    /** @param period month as "2026-11" */
    @JsonNaming(SnakeCaseStrategy.class)
    record OverageResponse(String period, long extraInvoices, BigDecimal amount, Instant dueAt, boolean overdue) {
    }

    /**
     * @param upgradeCharges what moving to each higher paid plan costs today, in pesos
     * @param extraPrices price of each invoice past the quota, in pesos
     */
    @JsonNaming(SnakeCaseStrategy.class)
    record OverviewResponse(String plan, boolean paymentsAvailable, Map<String, BigDecimal> prices,
            Map<String, BigDecimal> upgradeCharges, Instant currentPeriodEnd, String planAtPeriodEnd,
            String payerEmail, Map<String, BigDecimal> extraPrices, List<OverageResponse> pendingOverages) {

        static OverviewResponse from(BillingOverview o) {
            Map<String, BigDecimal> prices = new TreeMap<>();
            o.prices().forEach((plan, price) -> prices.put(code(plan), price));
            Map<String, BigDecimal> charges = new TreeMap<>();
            o.upgradeCharges().forEach((plan, charge) -> charges.put(code(plan), charge));
            Map<String, BigDecimal> extra = new TreeMap<>();
            o.extraPrices().forEach((plan, price) -> extra.put(code(plan), price));
            List<OverageResponse> pending = o.pendingOverages().stream()
                    .map(p -> new OverageResponse(YearMonth.from(p.period()).toString(), p.extraInvoices(),
                            p.amount(), p.dueAt(), p.overdue()))
                    .toList();
            return new OverviewResponse(code(o.plan()), o.paymentsAvailable(), prices, charges,
                    o.currentPeriodEnd(), code(o.planAtPeriodEnd()), o.payerEmail(), extra, pending);
        }
    }
}
