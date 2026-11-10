package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.IssuerProfileRepository;
import com.invoicing.domain.invoice.IssuerProfile;
import com.invoicing.domain.invoice.IssuerProfile.VatCondition;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class IssuerProfileJdbcRepository implements IssuerProfileRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;

    public IssuerProfileJdbcRepository(TenantTransactions transactions, JdbcClient jdbc) {
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    @Override
    public Optional<IssuerProfile> find(UUID tenantId) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT legal_name, trade_name, address, vat_condition, gross_income, activity_start
                        FROM issuer_profiles WHERE tenant_id = :tenantId
                        """)
                .param("tenantId", tenantId)
                .query((rs, row) -> new IssuerProfile(
                        rs.getString("legal_name"),
                        rs.getString("trade_name"),
                        rs.getString("address"),
                        VatCondition.valueOf(rs.getString("vat_condition")),
                        rs.getString("gross_income"),
                        rs.getObject("activity_start", LocalDate.class)))
                .optional());
    }

    @Override
    public Optional<String> contactEmail(UUID tenantId) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc
                .sql("SELECT contact_email FROM tenants WHERE id = :tenantId")
                .param("tenantId", tenantId)
                .query(String.class)
                .optional());
    }

    @Override
    public void save(UUID tenantId, IssuerProfile profile) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        INSERT INTO issuer_profiles (tenant_id, legal_name, trade_name, address, vat_condition,
                            gross_income, activity_start)
                        VALUES (:tenantId, :legalName, :tradeName, :address, :vatCondition, :grossIncome, :activityStart)
                        ON CONFLICT (tenant_id) DO UPDATE SET legal_name = EXCLUDED.legal_name,
                            trade_name = EXCLUDED.trade_name, address = EXCLUDED.address,
                            vat_condition = EXCLUDED.vat_condition, gross_income = EXCLUDED.gross_income,
                            activity_start = EXCLUDED.activity_start, updated_at = now()
                        """)
                .param("tenantId", tenantId)
                .param("legalName", profile.legalName())
                .param("tradeName", profile.tradeName())
                .param("address", profile.address())
                .param("vatCondition", profile.vatCondition().name())
                .param("grossIncome", profile.grossIncome())
                .param("activityStart", profile.activityStart())
                .update());
    }
}
