package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.out.ConfiguracionAutoridadRepository;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.infrastructure.persistence.tenancy.TenantTransactions;
import java.sql.Types;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ConfiguracionAutoridadJdbcRepository implements ConfiguracionAutoridadRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;

    public ConfiguracionAutoridadJdbcRepository(TenantTransactions transactions, JdbcClient jdbc) {
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Integer> puntoVentaPorDefecto(UUID tenantId, Ambiente ambiente) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql(
                        "SELECT default_point_of_sale FROM authority_settings WHERE environment = :ambiente")
                .param("ambiente", ambiente.name())
                .query((rs, fila) -> Optional.ofNullable(rs.getObject("default_point_of_sale", Integer.class)))
                .optional()
                .flatMap(valor -> valor));
    }

    @Override
    public void guardarPuntoVentaPorDefecto(UUID tenantId, Ambiente ambiente, Integer puntoVenta) {
        transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        INSERT INTO authority_settings (tenant_id, environment, default_point_of_sale)
                        VALUES (:tenantId, :ambiente, :punto)
                        ON CONFLICT (tenant_id, environment)
                        DO UPDATE SET default_point_of_sale = EXCLUDED.default_point_of_sale, updated_at = now()
                        """)
                .param("tenantId", tenantId)
                .param("ambiente", ambiente.name())
                .param("punto", puntoVenta, Types.INTEGER)
                .update());
    }
}
