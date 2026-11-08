package com.facturacion.infrastructure.persistence.adapter;

import static com.facturacion.application.port.out.FacturacionAutoridadException.Motivo.NUMERACION_OCUPADA;

import com.facturacion.application.port.out.BloqueoNumeracionPort;
import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.infrastructure.autoridad.wsfe.WsfeProperties;
import com.facturacion.infrastructure.persistence.tenancy.TenantTransactions;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Bloqueo con pg_try_advisory_xact_lock, válido para todas las instancias. La transacción que lo
 * sostiene no escribe nada; la acción persiste en transacciones propias, así sus cambios quedan
 * confirmados aunque luego falle algo.
 *
 * <p>Quien no obtiene el bloqueo libera la conexión y vuelve a intentar, en lugar de esperar con
 * una conexión tomada.
 */
@Component
public class BloqueoNumeracionAdapter implements BloqueoNumeracionPort {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final WsfeProperties properties;

    public BloqueoNumeracionAdapter(TenantTransactions transactions, JdbcClient jdbc, WsfeProperties properties) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @Override
    public <T> T ejecutarConBloqueo(UUID tenantId, String clave, Supplier<T> accion) {
        long limiteNanos = System.nanoTime() + properties.numberingWait().toNanos();
        while (true) {
            Optional<T> resultado = transactions.executeInNewTransaction(tenantId,
                    () -> intentarBloquear(clave) ? Optional.of(accion.get()) : Optional.empty());
            if (resultado.isPresent()) {
                return resultado.get();
            }
            esperar(limiteNanos);
        }
    }

    private boolean intentarBloquear(String clave) {
        return jdbc.sql("SELECT pg_try_advisory_xact_lock(hashtextextended(:clave, 0))")
                .param("clave", clave)
                .query(Boolean.class)
                .single();
    }

    private void esperar(long limiteNanos) {
        if (System.nanoTime() - limiteNanos >= 0) {
            throw new FacturacionAutoridadException(NUMERACION_OCUPADA,
                    "Hay otra emisión en curso para el mismo punto de venta y tipo de comprobante");
        }
        try {
            Thread.sleep(properties.numberingPollInterval());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FacturacionAutoridadException(NUMERACION_OCUPADA, "Se interrumpió la espera de la numeración");
        }
    }
}
