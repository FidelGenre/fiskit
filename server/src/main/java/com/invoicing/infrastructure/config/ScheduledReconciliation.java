package com.invoicing.infrastructure.config;

import com.invoicing.application.port.in.ReconcileInvoicesUseCase;
import com.invoicing.application.port.in.ReconcileInvoicesUseCase.Summary;
import com.invoicing.application.port.in.RetryInvoicesUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs reconciliation periodically. Every instance runs it; the lock prevents duplicate work. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.reconciliation.enabled", havingValue = "true")
public class ScheduledReconciliation {

    private static final Logger log = LoggerFactory.getLogger(ScheduledReconciliation.class);

    private final ReconcileInvoicesUseCase reconcile;
    private final RetryInvoicesUseCase retries;

    public ScheduledReconciliation(ReconcileInvoicesUseCase reconcile, RetryInvoicesUseCase retries) {
        this.retries = retries;
        this.reconcile = reconcile;
    }

    @Scheduled(fixedDelayString = "${app.reconciliation.interval}", initialDelayString = "${app.reconciliation.interval}")
    void run() {
        Summary summary = reconcile.reconcilePending();
        if (summary.total() > 0) {
            log.info("Reconciliation: authorized={} released={} failed={}",
                    summary.authorized(), summary.released(), summary.failed());
        }
    }

    /** Issues again the invoices that could not reach the tax authority. */
    @Scheduled(fixedDelayString = "PT30S", initialDelayString = "PT1M")
    void retry() {
        RetryInvoicesUseCase.Summary summary = retries.retryDue();
        if (summary.total() > 0) {
            log.info("Retries: authorized={} rejected={} rescheduled={} failed={}", summary.authorized(),
                    summary.rejected(), summary.rescheduled(), summary.failed());
        }
    }
}
