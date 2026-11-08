package com.invoicing.infrastructure.persistence.adapter;

import static com.invoicing.application.port.out.AuthorityInvoicingException.Reason.NUMBERING_BUSY;

import com.invoicing.application.port.out.NumberingLockPort;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.infrastructure.authority.wsfe.WsfeProperties;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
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
public class NumberingLockAdapter implements NumberingLockPort {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final WsfeProperties properties;

    public NumberingLockAdapter(TenantTransactions transactions, JdbcClient jdbc, WsfeProperties properties) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.properties = properties;
    }

    @Override
    public <T> T runWithLock(UUID tenantId, String key, Supplier<T> action) {
        long limitNanos = System.nanoTime() + properties.numberingWait().toNanos();
        while (true) {
            Optional<T> result = transactions.executeInNewTransaction(tenantId,
                    () -> tryLock(key) ? Optional.of(action.get()) : Optional.empty());
            if (result.isPresent()) {
                return result.get();
            }
            pause(limitNanos);
        }
    }

    private boolean tryLock(String key) {
        return jdbc.sql("SELECT pg_try_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", key)
                .query(Boolean.class)
                .single();
    }

    private void pause(long limitNanos) {
        if (System.nanoTime() - limitNanos >= 0) {
            throw new AuthorityInvoicingException(NUMBERING_BUSY,
                    "Hay otra emisión en curso para el mismo punto de venta y tipo de comprobante");
        }
        try {
            Thread.sleep(properties.numberingPollInterval());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AuthorityInvoicingException(NUMBERING_BUSY, "Se interrumpió la espera de la numeración");
        }
    }
}
