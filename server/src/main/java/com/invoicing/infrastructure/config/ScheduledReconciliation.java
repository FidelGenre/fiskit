package com.invoicing.infrastructure.config;

import com.invoicing.application.port.in.ReconcileInvoicesUseCase;
import com.invoicing.application.port.in.ReconcileInvoicesUseCase.Summary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Ejecuta la reconciliación periódicamente. Cada instancia la corre; el bloqueo evita trabajo duplicado. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.reconciliation.enabled", havingValue = "true")
public class ScheduledReconciliation {

    private static final Logger log = LoggerFactory.getLogger(ScheduledReconciliation.class);

    private final ReconcileInvoicesUseCase reconcile;

    public ScheduledReconciliation(ReconcileInvoicesUseCase reconcile) {
        this.reconcile = reconcile;
    }

    @Scheduled(fixedDelayString = "${app.reconciliation.interval}", initialDelayString = "${app.reconciliation.interval}")
    void run() {
        Summary summary = reconcile.reconcilePending();
        if (summary.total() > 0) {
            log.info("Reconciliación: autorizadas={} liberadas={} fallidas={}",
                    summary.authorized(), summary.released(), summary.failed());
        }
    }
}
