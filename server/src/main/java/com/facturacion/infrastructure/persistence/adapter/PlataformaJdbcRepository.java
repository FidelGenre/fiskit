package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.in.AdministrarPlataformaUseCase.AccionAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.EmpresaAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.EstadoEmpresa;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.ResumenPlataforma;
import com.facturacion.application.port.out.PlataformaRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lecturas entre empresas para el panel de admin. invoices tiene Row Level Security: para contar las
 * facturas de todas las empresas, la transacción activa app.platform_admin, que la política
 * platform_admin_read (V5) solo acepta para LEER. Termina con la transacción.
 *
 * <p>Cross-company reads for the admin panel. To count invoices across companies, the transaction
 * sets app.platform_admin, which the platform_admin_read policy accepts for reads only.
 */
@Repository
public class PlataformaJdbcRepository implements PlataformaRepository {

    private static final String SELECT_EMPRESA = """
            SELECT t.id, t.legal_name, t.contact_email, t.status, t.created_at,
                   u.name AS owner_name, u.email AS owner_email, u.email_verified_at IS NOT NULL AS verificado,
                   u.last_login_at,
                   (SELECT count(*) FROM api_keys k WHERE k.tenant_id = t.id AND k.revoked_at IS NULL
                        AND (k.expires_at IS NULL OR k.expires_at > now())) AS api_keys,
                   coalesce(f.mes, 0) AS facturas_mes, coalesce(f.total, 0) AS facturas_total
            FROM tenants t
            LEFT JOIN LATERAL (
                SELECT name, email, email_verified_at, last_login_at FROM users
                WHERE tenant_id = t.id ORDER BY created_at LIMIT 1
            ) u ON true
            LEFT JOIN LATERAL (
                SELECT count(*) AS total,
                       count(*) FILTER (WHERE i.status = 'AUTHORIZED' AND i.environment = 'LIVE'
                                        AND i.created_at >= :desde) AS mes
                FROM invoices i WHERE i.tenant_id = t.id
            ) f ON true
            """;

    private final JdbcClient jdbc;
    private final TransactionTemplate transaccion;

    public PlataformaJdbcRepository(JdbcClient jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transaccion = new TransactionTemplate(transactionManager);
        this.transaccion.setReadOnly(true);
    }

    @Override
    public ResumenPlataforma resumen(Instant desde) {
        return comoAdmin(() -> jdbc.sql("""
                        SELECT (SELECT count(*) FROM tenants) AS empresas,
                               (SELECT count(*) FROM tenants WHERE status = 'ACTIVE') AS activas,
                               (SELECT count(*) FROM tenants WHERE status = 'SUSPENDED') AS suspendidas,
                               (SELECT count(*) FROM invoices WHERE status = 'AUTHORIZED' AND environment = 'LIVE'
                                    AND created_at >= :desde) AS facturas_mes
                        """)
                .param("desde", desde.atOffset(ZoneOffset.UTC))
                .query((rs, fila) -> new ResumenPlataforma(rs.getLong("empresas"), rs.getLong("activas"),
                        rs.getLong("suspendidas"), rs.getLong("facturas_mes")))
                .single());
    }

    @Override
    public List<EmpresaAdmin> empresas(String busqueda, Instant desde, int limite) {
        return comoAdmin(() -> jdbc.sql(SELECT_EMPRESA + """
                        WHERE :patron = '' OR t.legal_name ILIKE :patron ESCAPE '\\'
                           OR t.contact_email ILIKE :patron ESCAPE '\\'
                        ORDER BY t.created_at DESC
                        LIMIT :limite
                        """)
                .param("desde", desde.atOffset(ZoneOffset.UTC))
                .param("patron", busqueda.isEmpty() ? "" : "%" + escaparLike(busqueda) + "%")
                .param("limite", limite)
                .query(PlataformaJdbcRepository::empresa)
                .list());
    }

    @Override
    public Optional<EmpresaAdmin> empresa(UUID empresaId, Instant desde) {
        return comoAdmin(() -> jdbc.sql(SELECT_EMPRESA + " WHERE t.id = :id")
                .param("desde", desde.atOffset(ZoneOffset.UTC))
                .param("id", empresaId)
                .query(PlataformaJdbcRepository::empresa)
                .optional());
    }

    @Override
    public boolean cambiarEstado(UUID empresaId, EstadoEmpresa actual, EstadoEmpresa nuevo) {
        return jdbc.sql("UPDATE tenants SET status = :nuevo WHERE id = :id AND status = :actual")
                .param("nuevo", nuevo.codigo())
                .param("actual", actual.codigo())
                .param("id", empresaId)
                .update() == 1;
    }

    @Override
    public void registrarAccion(UUID adminId, String accion, UUID empresaId, String detalle) {
        jdbc.sql("INSERT INTO admin_audit_log (admin_id, action, tenant_id, details) VALUES (:admin, :accion, :empresa, :detalle)")
                .param("admin", adminId)
                .param("accion", accion)
                .param("empresa", empresaId)
                .param("detalle", detalle)
                .update();
    }

    @Override
    public List<AccionAdmin> acciones(int limite) {
        return jdbc.sql("""
                        SELECT l.id, a.email, l.action, l.tenant_id, t.legal_name, l.details, l.created_at
                        FROM admin_audit_log l
                        JOIN platform_admins a ON a.id = l.admin_id
                        LEFT JOIN tenants t ON t.id = l.tenant_id
                        ORDER BY l.id DESC
                        LIMIT :limite
                        """)
                .param("limite", limite)
                .query((rs, fila) -> new AccionAdmin(rs.getLong("id"), rs.getString("email"), rs.getString("action"),
                        rs.getObject("tenant_id", UUID.class), rs.getString("legal_name"), rs.getString("details"),
                        instante(rs, "created_at")))
                .list();
    }

    /** Ejecuta en una transacción de solo lectura con el permiso de admin activo. */
    private <T> T comoAdmin(Supplier<T> consulta) {
        return transaccion.execute(estado -> {
            jdbc.sql("SELECT set_config('app.platform_admin', 'on', true)").query(String.class).single();
            return consulta.get();
        });
    }

    private static EmpresaAdmin empresa(ResultSet rs, int fila) throws SQLException {
        return new EmpresaAdmin(rs.getObject("id", UUID.class), rs.getString("legal_name"),
                rs.getString("contact_email"), EstadoEmpresa.desde(rs.getString("status")), instante(rs, "created_at"),
                rs.getString("owner_name"), rs.getString("owner_email"), rs.getBoolean("verificado"),
                instante(rs, "last_login_at"), rs.getLong("api_keys"), rs.getLong("facturas_mes"),
                rs.getLong("facturas_total"));
    }

    private static Instant instante(ResultSet rs, String columna) throws SQLException {
        OffsetDateTime valor = rs.getObject(columna, OffsetDateTime.class);
        return valor == null ? null : valor.toInstant();
    }

    /** Lo que escribe el admin se busca literal: % y _ no son comodines. */
    static String escaparLike(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
