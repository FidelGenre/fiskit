package com.invoicing.infrastructure.persistence.tenancy;

import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Runs code in a transaction with the tenant context that Row Level Security requires. */
@Component
public class TenantTransactions {

    private final TransactionTemplate newTransaction;
    private final JdbcClient jdbc;

    public TenantTransactions(PlatformTransactionManager transactionManager, JdbcClient jdbc) {
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.jdbc = jdbc;
    }

    /** Always opens a new transaction, so its commit does not depend on the caller's. */
    public <T> T executeInNewTransaction(UUID tenantId, Supplier<T> action) {
        return newTransaction.execute(status -> {
            jdbc.sql("SELECT set_config('app.tenant_id', :tenantId, true)")
                    .param("tenantId", tenantId.toString())
                    .query(String.class)
                    .single();
            return action.get();
        });
    }
}
