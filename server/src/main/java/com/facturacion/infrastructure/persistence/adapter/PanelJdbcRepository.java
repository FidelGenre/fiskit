package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.in.ConsultarPanelUseCase.EventoFactura;
import com.facturacion.application.port.out.PanelRepository;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.factura.TipoComprobante;
import com.facturacion.infrastructure.persistence.tenancy.TenantTransactions;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Consultas del dashboard. Row Level Security limita cada una al tenant de la transacción. */
@Repository
public class PanelJdbcRepository implements PanelRepository {

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;

    public PanelJdbcRepository(TenantTransactions transactions, JdbcClient jdbc) {
        this.transactions = transactions;
        this.jdbc = jdbc;
    }

    @Override
    public Conteo contar(UUID tenantId, Ambiente ambiente, Instant desde, Instant hasta) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT count(*) FILTER (WHERE status = 'AUTHORIZED') AS autorizadas,
                               count(*) FILTER (WHERE status = 'REJECTED') AS rechazadas,
                               count(*) FILTER (WHERE status IN ('PENDING', 'PROCESSING', 'RECONCILING')) AS en_curso
                        FROM invoices
                        WHERE environment = :ambiente AND created_at >= :desde AND created_at < :hasta
                        """)
                .param("ambiente", ambiente.name())
                .param("desde", desde.atOffset(ZoneOffset.UTC))
                .param("hasta", hasta.atOffset(ZoneOffset.UTC))
                .query((rs, fila) -> new Conteo(rs.getLong("autorizadas"), rs.getLong("rechazadas"), rs.getLong("en_curso")))
                .single());
    }

    @Override
    public List<EventoFactura> eventosRecientes(UUID tenantId, Ambiente ambiente, int limite) {
        return transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                        SELECT l.id, l.invoice_id, l.created_at, l.event_type, l.previous_status, l.new_status,
                               l.authority_operation, l.error_code, l.error_message,
                               i.point_of_sale, i.voucher_type, i.voucher_number
                        FROM invoice_logs l JOIN invoices i ON i.id = l.invoice_id
                        WHERE i.environment = :ambiente
                        ORDER BY l.id DESC
                        LIMIT :limite
                        """)
                .param("ambiente", ambiente.name())
                .param("limite", limite)
                .query((rs, fila) -> new EventoFactura(
                        rs.getLong("id"),
                        rs.getObject("invoice_id", UUID.class),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getString("event_type"),
                        rs.getString("previous_status"),
                        rs.getString("new_status"),
                        rs.getString("authority_operation"),
                        rs.getString("error_code"),
                        rs.getString("error_message"),
                        rs.getInt("point_of_sale"),
                        TipoComprobante.desdeCodigo(rs.getInt("voucher_type")),
                        rs.getObject("voucher_number", Long.class)))
                .list());
    }
}
