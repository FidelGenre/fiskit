package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo;
import com.facturacion.domain.certificado.ServicioAutoridad;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Persistencia de tickets y bloqueos de WSAA. Debe usarse dentro de
 * {@code TenantTransactions}: Row Level Security filtra por el tenant de la transacción.
 */
@Repository
public class AccessTicketRepository {

    private final JdbcClient jdbc;

    public AccessTicketRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<TicketCifrado> buscar(UUID credencialId, ServicioAutoridad servicio) {
        return jdbc.sql("""
                        SELECT token_ciphertext, sign_ciphertext, generated_at, expires_at
                        FROM access_tickets
                        WHERE credential_id = :credencialId AND service = :servicio
                        """)
                .param("credencialId", credencialId)
                .param("servicio", servicio.codigo())
                .query((rs, fila) -> new TicketCifrado(
                        rs.getBytes("token_ciphertext"),
                        rs.getBytes("sign_ciphertext"),
                        rs.getObject("generated_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    public void guardar(UUID tenantId, UUID credencialId, ServicioAutoridad servicio, TicketCifrado ticket) {
        jdbc.sql("""
                        INSERT INTO access_tickets
                            (tenant_id, credential_id, service, token_ciphertext, sign_ciphertext,
                             generated_at, expires_at)
                        VALUES (:tenantId, :credencialId, :servicio, :token, :sign, :generadoEn, :expiraEn)
                        ON CONFLICT (credential_id, service) DO UPDATE SET
                            token_ciphertext = EXCLUDED.token_ciphertext,
                            sign_ciphertext  = EXCLUDED.sign_ciphertext,
                            generated_at     = EXCLUDED.generated_at,
                            expires_at       = EXCLUDED.expires_at
                        """)
                .param("tenantId", tenantId)
                .param("credencialId", credencialId)
                .param("servicio", servicio.codigo())
                .param("token", ticket.token())
                .param("sign", ticket.sign())
                .param("generadoEn", utc(ticket.generadoEn()))
                .param("expiraEn", utc(ticket.expiraEn()))
                .update();
    }

    /**
     * Toma, sin esperar, un lock que coordina a todas las instancias y se libera con la transacción.
     *
     * @return false si otra transacción está renovando el mismo ticket
     */
    public boolean intentarBloquearRenovacion(UUID credencialId, ServicioAutoridad servicio) {
        return jdbc.sql("SELECT pg_try_advisory_xact_lock(hashtextextended(:clave, 0))")
                .param("clave", credencialId + ":" + servicio.codigo())
                .query(Boolean.class)
                .single();
    }

    public Optional<EsperaWsaa> buscarEspera(UUID credencialId, ServicioAutoridad servicio) {
        return jdbc.sql("""
                        SELECT blocked_until, reason, error_code
                        FROM wsaa_backoffs
                        WHERE credential_id = :credencialId AND service = :servicio
                        """)
                .param("credencialId", credencialId)
                .param("servicio", servicio.codigo())
                .query((rs, fila) -> new EsperaWsaa(
                        rs.getObject("blocked_until", OffsetDateTime.class).toInstant(),
                        Motivo.valueOf(rs.getString("reason")),
                        rs.getString("error_code")))
                .optional();
    }

    public void guardarEspera(UUID tenantId, UUID credencialId, ServicioAutoridad servicio, EsperaWsaa espera) {
        jdbc.sql("""
                        INSERT INTO wsaa_backoffs
                            (tenant_id, credential_id, service, blocked_until, reason, error_code)
                        VALUES (:tenantId, :credencialId, :servicio, :hasta, :motivo, :codigo)
                        ON CONFLICT (credential_id, service) DO UPDATE SET
                            blocked_until = EXCLUDED.blocked_until,
                            reason        = EXCLUDED.reason,
                            error_code    = EXCLUDED.error_code
                        """)
                .param("tenantId", tenantId)
                .param("credencialId", credencialId)
                .param("servicio", servicio.codigo())
                .param("hasta", utc(espera.hasta()))
                .param("motivo", espera.motivo().name())
                .param("codigo", espera.codigoAutoridad())
                .update();
    }

    public void eliminarEspera(UUID credencialId, ServicioAutoridad servicio) {
        jdbc.sql("DELETE FROM wsaa_backoffs WHERE credential_id = :credencialId AND service = :servicio")
                .param("credencialId", credencialId)
                .param("servicio", servicio.codigo())
                .update();
    }

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }

    public record TicketCifrado(byte[] token, byte[] sign, Instant generadoEn, Instant expiraEn) {
    }

    public record EsperaWsaa(Instant hasta, Motivo motivo, String codigoAutoridad) {
    }
}
