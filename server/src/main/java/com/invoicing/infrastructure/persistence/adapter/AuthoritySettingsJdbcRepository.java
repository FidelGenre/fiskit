package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.AuthoritySettingsRepository;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.sql.Types;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AuthoritySettingsJdbcRepository implements AuthoritySettingsRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;

    public AuthoritySettingsJdbcRepository(TenantTransactions transactions, JdbcClient jdbc) {
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Integer> defaultPointOfSale(UUID tenantId, Environment environment) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(
                        "SELECT default_point_of_sale FROM authority_settings WHERE environment = :environment")
                .param("environment", environment.name())
                .query((rs, row) -> Optional.ofNullable(rs.getObject("default_point_of_sale", Integer.class)))
                .optional()
                .flatMap(value -> value));
    }

    @Override
    public void saveDefaultPointOfSale(UUID tenantId, Environment environment, Integer pointOfSale) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        INSERT INTO authority_settings (tenant_id, environment, default_point_of_sale)
                        VALUES (:tenantId, :environment, :point)
                        ON CONFLICT (tenant_id, environment)
                        DO UPDATE SET default_point_of_sale = EXCLUDED.default_point_of_sale, updated_at = now()
                        """)
                .param("tenantId", tenantId)
                .param("environment", environment.name())
                .param("point", pointOfSale, Types.INTEGER)
                .update());
    }
}
