package com.facturacion.infrastructure.config;

import com.facturacion.application.port.in.ReconciliarFacturasUseCase;
import com.facturacion.application.port.in.ReconciliarFacturasUseCase.Resumen;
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
public class ReconciliacionProgramada {

    private static final Logger log = LoggerFactory.getLogger(ReconciliacionProgramada.class);

    private final ReconciliarFacturasUseCase reconciliar;

    public ReconciliacionProgramada(ReconciliarFacturasUseCase reconciliar) {
        this.reconciliar = reconciliar;
    }

    @Scheduled(fixedDelayString = "${app.reconciliation.interval}", initialDelayString = "${app.reconciliation.interval}")
    void ejecutar() {
        Resumen resumen = reconciliar.reconciliarPendientes();
        if (resumen.total() > 0) {
            log.info("Reconciliación: autorizadas={} liberadas={} fallidas={}",
                    resumen.autorizadas(), resumen.liberadas(), resumen.fallidas());
        }
    }
}
