package com.facturacion.infrastructure.persistence.adapter;

import static com.facturacion.domain.factura.EstadoFactura.AUTHORIZED;
import static com.facturacion.domain.factura.EstadoFactura.PENDING;
import static com.facturacion.domain.factura.EstadoFactura.PROCESSING;
import static com.facturacion.domain.factura.EstadoFactura.RECONCILING;
import static com.facturacion.domain.factura.EstadoFactura.REJECTED;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.port.out.FacturaRepository;
import com.facturacion.application.port.out.IdempotenciaConflictoException;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.EstadoFactura;
import com.facturacion.domain.factura.Factura;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.TipoComprobante;
import com.facturacion.infrastructure.persistence.tenancy.TenantTransactions;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Persistencia de invoices e invoice_logs. Cada operación confirma su propia transacción. */
@Repository
public class FacturaJdbcRepository implements FacturaRepository {

    private static final TypeReference<List<MensajeAutoridad>> MENSAJES = new TypeReference<>() {
    };
    private static final String COLUMNAS = """
            id, status, point_of_sale, voucher_type, voucher_number, cae, cae_due_date,
            authority_observations::text AS observaciones, authority_errors::text AS errores
            """;

    private final TenantTransactions transactions;
    private final JdbcClient jdbc;
    private final JsonMapper json;

    public FacturaJdbcRepository(TenantTransactions transactions, JdbcClient jdbc, JsonMapper json) {
        this.transactions = transactions;
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public Factura registrar(ContextoTenant contexto, UUID credencialId, String idempotencyKey, DatosFactura datos) {
        String payload = json.writeValueAsString(datos);
        byte[] hash = sha256(payload);
        return transactions.executeInNewTransaction(contexto.tenantId(), () -> {
            Optional<UUID> nueva = insertar(contexto, credencialId, idempotencyKey, datos, payload, hash);
            if (nueva.isPresent()) {
                registrarEvento(contexto.tenantId(), nueva.get(), "CREATED", null, PENDING, null, null, null);
                return leer(nueva.get());
            }
            if (idempotencyKey == null) {
                throw new IllegalStateException("No existe la credencial " + credencialId + " para el tenant");
            }
            return existentePorClave(contexto, idempotencyKey, hash);
        });
    }

    private Optional<UUID> insertar(ContextoTenant contexto, UUID credencialId, String idempotencyKey,
            DatosFactura datos, String payload, byte[] hash) {
        // El hash del CUIT emisor se toma de la credencial, que nunca sale descifrada de la base
        return jdbc.sql("""
                        INSERT INTO invoices (tenant_id, credential_id, environment, issuer_cuit_hash,
                            idempotency_key, request_hash, point_of_sale, voucher_type, voucher_date, concept,
                            receiver_doc_type, receiver_doc_number, receiver_vat_condition_id, currency_id,
                            exchange_rate, total_amount, request_payload)
                        SELECT c.tenant_id, c.id, :ambiente, c.cuit_hash, :clave, :hash, :puntoVenta, :tipo, :fecha,
                            :concepto, :tipoDoc, :numeroDoc, :condicionIva, :moneda, :cotizacion, :total,
                            CAST(:payload AS jsonb)
                        FROM credentials c
                        WHERE c.id = :credencialId AND c.tenant_id = :tenantId
                        ON CONFLICT (tenant_id, environment, idempotency_key) DO NOTHING
                        RETURNING id
                        """)
                .param("ambiente", contexto.ambiente().name())
                .param("clave", idempotencyKey)
                .param("hash", hash)
                .param("puntoVenta", datos.puntoVenta())
                .param("tipo", datos.tipo().codigo())
                .param("fecha", datos.fecha())
                .param("concepto", datos.concepto().codigo())
                .param("tipoDoc", datos.receptor().tipoDocumento().codigo())
                .param("numeroDoc", datos.receptor().numeroDocumento())
                .param("condicionIva", datos.receptor().condicionIvaId())
                .param("moneda", datos.moneda().codigo())
                .param("cotizacion", datos.moneda().cotizacion())
                .param("total", datos.importes().total())
                .param("payload", payload)
                .param("credencialId", credencialId)
                .param("tenantId", contexto.tenantId())
                .query(UUID.class)
                .optional();
    }

    private Factura existentePorClave(ContextoTenant contexto, String idempotencyKey, byte[] hash) {
        record Existente(UUID id, byte[] hash) {
        }
        Existente existente = jdbc.sql("""
                        SELECT id, request_hash FROM invoices
                        WHERE tenant_id = :tenantId AND environment = :ambiente AND idempotency_key = :clave
                        """)
                .param("tenantId", contexto.tenantId())
                .param("ambiente", contexto.ambiente().name())
                .param("clave", idempotencyKey)
                .query((rs, fila) -> new Existente(rs.getObject("id", UUID.class), rs.getBytes("request_hash")))
                .single();
        if (!Arrays.equals(existente.hash(), hash)) {
            throw new IdempotenciaConflictoException(idempotencyKey);
        }
        return leer(existente.id());
    }

    @Override
    public Factura obtener(UUID tenantId, UUID facturaId) {
        return transactions.executeInNewTransaction(tenantId, () -> leer(facturaId));
    }

    @Override
    public Optional<Factura> buscar(ContextoTenant contexto, UUID facturaId) {
        return transactions.executeInNewTransaction(contexto.tenantId(), () -> jdbc
                .sql("SELECT " + COLUMNAS + " FROM invoices WHERE id = :id AND environment = :ambiente")
                .param("id", facturaId)
                .param("ambiente", contexto.ambiente().name())
                .query(this::mapear)
                .optional());
    }

    @Override
    public Factura asignarNumero(UUID tenantId, UUID facturaId, long numero) {
        return transicionar(tenantId, facturaId, Set.of(PENDING), PROCESSING,
                "voucher_number = :numero", parametros("numero", numero),
                "FECAESolicitar", null, "Número asignado: " + numero);
    }

    @Override
    public Factura registrarAutorizacion(UUID tenantId, UUID facturaId, long numero, String cae,
            LocalDate caeVencimiento, List<MensajeAutoridad> observaciones) {
        return transicionar(tenantId, facturaId, Set.of(PROCESSING, RECONCILING), AUTHORIZED, """
                        voucher_number = :numero, cae = :cae, cae_due_date = :vencimiento, authority_result = 'A',
                        authority_errors = NULL, authority_observations = CAST(:observaciones AS jsonb)
                        """,
                parametros("numero", numero, "cae", cae, "vencimiento", caeVencimiento,
                        "observaciones", aJson(observaciones)),
                "FECAESolicitar", null, "CAE " + cae);
    }

    @Override
    public Factura registrarRechazo(UUID tenantId, UUID facturaId, List<MensajeAutoridad> errores,
            List<MensajeAutoridad> observaciones) {
        String codigo = errores.isEmpty() ? null : Integer.toString(errores.getFirst().codigo());
        return transicionar(tenantId, facturaId, Set.of(PROCESSING), REJECTED, """
                        voucher_number = NULL, authority_result = 'R',
                        authority_errors = CAST(:errores AS jsonb), authority_observations = CAST(:observaciones AS jsonb)
                        """,
                parametros("errores", aJson(errores), "observaciones", aJson(observaciones)),
                "FECAESolicitar", codigo, resumen(errores.isEmpty() ? observaciones : errores));
    }

    @Override
    public Factura marcarParaReconciliar(UUID tenantId, UUID facturaId, String motivo) {
        return transicionar(tenantId, facturaId, Set.of(PROCESSING), RECONCILING, null, parametros(),
                "FECAESolicitar", null, motivo);
    }

    @Override
    public Factura liberarNumero(UUID tenantId, UUID facturaId, String motivo) {
        return transicionar(tenantId, facturaId, Set.of(PROCESSING, RECONCILING), PENDING,
                "voucher_number = NULL", parametros(), null, null, motivo);
    }

    /** Como Map.of, pero admite valores null, que se guardan como NULL. */
    private static Map<String, Object> parametros(Object... claveValor) {
        Map<String, Object> mapa = new HashMap<>();
        for (int i = 0; i < claveValor.length; i += 2) {
            mapa.put((String) claveValor[i], claveValor[i + 1]);
        }
        return mapa;
    }

    @Override
    public void registrarFallo(UUID tenantId, UUID facturaId, String operacionAutoridad, String codigo, String mensaje) {
        transactions.executeInNewTransaction(tenantId, () -> {
            registrarEvento(tenantId, facturaId, "AUTHORITY_ERROR", null, null, operacionAutoridad, codigo, mensaje);
            return null;
        });
    }

    /**
     * Recorre los tenants activos y busca en cada uno con su propio contexto de Row Level Security. La
     * consulta por tenant usa el índice parcial idx_invoices_unfinished.
     *
     * <p>Escala bien hasta miles de tenants. Con muchos más, conviene un rol de base dedicado a tareas
     * internas (con BYPASSRLS) que haga una sola consulta global.
     */
    @Override
    public List<FacturaPorReconciliar> buscarPorReconciliar(Instant antesDe, int limite) {
        List<UUID> tenants = jdbc.sql("SELECT id FROM tenants WHERE status = 'ACTIVE' ORDER BY id")
                .query(UUID.class)
                .list();
        List<FacturaPorReconciliar> encontradas = new ArrayList<>();
        for (UUID tenantId : tenants) {
            int restantes = limite - encontradas.size();
            if (restantes <= 0) {
                break;
            }
            encontradas.addAll(transactions.executeInNewTransaction(tenantId, () -> jdbc.sql("""
                            SELECT tenant_id, id, environment, point_of_sale, voucher_type, receiver_doc_type,
                                   receiver_doc_number, voucher_date, total_amount
                            FROM invoices
                            WHERE status IN ('PROCESSING', 'RECONCILING') AND updated_at < :antesDe
                            ORDER BY updated_at
                            LIMIT :restantes
                            """)
                    .param("antesDe", antesDe.atOffset(ZoneOffset.UTC))
                    .param("restantes", restantes)
                    .query((rs, fila) -> new FacturaPorReconciliar(
                            rs.getObject("tenant_id", UUID.class),
                            rs.getObject("id", UUID.class),
                            Ambiente.valueOf(rs.getString("environment")),
                            rs.getInt("point_of_sale"),
                            TipoComprobante.desdeCodigo(rs.getInt("voucher_type")),
                            rs.getInt("receiver_doc_type"),
                            rs.getLong("receiver_doc_number"),
                            rs.getObject("voucher_date", LocalDate.class),
                            rs.getBigDecimal("total_amount")))
                    .list()));
        }
        return encontradas;
    }

    private Factura transicionar(UUID tenantId, UUID facturaId, Set<EstadoFactura> permitidos, EstadoFactura nuevo,
            String asignaciones, Map<String, ?> parametros, String operacionAutoridad, String codigo, String mensaje) {
        return transactions.executeInNewTransaction(tenantId, () -> {
            EstadoFactura anterior = jdbc.sql("SELECT status FROM invoices WHERE id = :id FOR UPDATE")
                    .param("id", facturaId)
                    .query((rs, fila) -> EstadoFactura.valueOf(rs.getString("status")))
                    .single();
            if (!permitidos.contains(anterior)) {
                throw new IllegalStateException(
                        "Transición no permitida para la factura " + facturaId + ": " + anterior + " a " + nuevo);
            }
            String sets = asignaciones == null ? "" : ", " + asignaciones;
            jdbc.sql("UPDATE invoices SET status = :estado" + sets + " WHERE id = :id")
                    .params(parametros)
                    .param("estado", nuevo.name())
                    .param("id", facturaId)
                    .update();
            registrarEvento(tenantId, facturaId, "STATUS_CHANGED", anterior, nuevo, operacionAutoridad, codigo, mensaje);
            return leer(facturaId);
        });
    }

    private void registrarEvento(UUID tenantId, UUID facturaId, String tipo, EstadoFactura anterior,
            EstadoFactura nuevo, String operacionAutoridad, String codigo, String mensaje) {
        jdbc.sql("""
                        INSERT INTO invoice_logs (tenant_id, invoice_id, event_type, previous_status, new_status,
                            authority_operation, error_code, error_message)
                        VALUES (:tenantId, :facturaId, :tipo, :anterior, :nuevo, :operacion, :codigo, :mensaje)
                        """)
                .param("tenantId", tenantId)
                .param("facturaId", facturaId)
                .param("tipo", tipo)
                .param("anterior", anterior == null ? null : anterior.name())
                .param("nuevo", nuevo == null ? null : nuevo.name())
                .param("operacion", operacionAutoridad)
                .param("codigo", codigo)
                .param("mensaje", mensaje)
                .update();
    }

    private Factura leer(UUID facturaId) {
        return jdbc.sql("SELECT " + COLUMNAS + " FROM invoices WHERE id = :id")
                .param("id", facturaId)
                .query(this::mapear)
                .single();
    }

    private Factura mapear(ResultSet rs, int fila) throws SQLException {
        return new Factura(
                rs.getObject("id", UUID.class),
                EstadoFactura.valueOf(rs.getString("status")),
                rs.getInt("point_of_sale"),
                TipoComprobante.desdeCodigo(rs.getInt("voucher_type")),
                rs.getObject("voucher_number", Long.class),
                rs.getString("cae"),
                rs.getObject("cae_due_date", LocalDate.class),
                desdeJson(rs.getString("observaciones")),
                desdeJson(rs.getString("errores")));
    }

    private String aJson(List<MensajeAutoridad> mensajes) {
        return mensajes.isEmpty() ? null : json.writeValueAsString(mensajes);
    }

    private List<MensajeAutoridad> desdeJson(String valor) {
        return valor == null ? List.of() : json.readValue(valor, MENSAJES);
    }

    private static String resumen(List<MensajeAutoridad> mensajes) {
        return mensajes.stream().map(m -> m.codigo() + ": " + m.mensaje()).reduce((a, b) -> a + " | " + b).orElse(null);
    }

    private static byte[] sha256(String valor) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
