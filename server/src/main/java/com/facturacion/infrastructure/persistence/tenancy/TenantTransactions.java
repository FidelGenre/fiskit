package com.facturacion.infrastructure.persistence.tenancy;

import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Ejecuta código en una transacción con el contexto del tenant que exige Row Level Security. */
@Component
public class TenantTransactions {

    private final TransactionTemplate nuevaTransaccion;
    private final JdbcClient jdbc;

    public TenantTransactions(PlatformTransactionManager transactionManager, JdbcClient jdbc) {
        this.nuevaTransaccion = new TransactionTemplate(transactionManager);
        this.nuevaTransaccion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.jdbc = jdbc;
    }

    /** Siempre abre una transacción nueva, para que su commit no dependa de la del llamador. */
    public <T> T executeInNewTransaction(UUID tenantId, Supplier<T> accion) {
        return nuevaTransaccion.execute(status -> {
            jdbc.sql("SELECT set_config('app.tenant_id', :tenantId, true)")
                    .param("tenantId", tenantId.toString())
                    .query(String.class)
                    .single();
            return accion.get();
        });
    }
}
