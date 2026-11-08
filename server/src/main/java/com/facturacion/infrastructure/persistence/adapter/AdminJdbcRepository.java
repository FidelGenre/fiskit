package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.command.SesionAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.PerfilAdmin;
import com.facturacion.application.port.out.AdminRepository;
import com.facturacion.application.port.out.UsuarioRepository.UsuarioParaIngreso;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Admins de la plataforma y sus sesiones. / Platform admins and their sessions. */
@Repository
public class AdminJdbcRepository implements AdminRepository {

    private final JdbcClient jdbc;

    public AdminJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UsuarioParaIngreso> buscarParaIngreso(String email) {
        return jdbc.sql("SELECT id, password_hash, locked_until, status = 'ACTIVE' AS activo FROM platform_admins WHERE email = :email")
                .param("email", email)
                .query((rs, fila) -> {
                    OffsetDateTime bloqueado = rs.getObject("locked_until", OffsetDateTime.class);
                    return new UsuarioParaIngreso(rs.getObject("id", UUID.class), rs.getString("password_hash"),
                            rs.getBoolean("activo"), bloqueado == null ? null : bloqueado.toInstant());
                })
                .optional();
    }

    @Override
    public void registrarFallo(UUID adminId, int maximoFallos, Instant bloquearHasta) {
        jdbc.sql("""
                        UPDATE platform_admins SET
                            locked_until  = CASE WHEN failed_logins + 1 >= :maximo THEN :hasta ELSE locked_until END,
                            failed_logins = CASE WHEN failed_logins + 1 >= :maximo THEN 0 ELSE failed_logins + 1 END
                        WHERE id = :id
                        """)
                .param("maximo", maximoFallos)
                .param("hasta", bloquearHasta.atOffset(ZoneOffset.UTC))
                .param("id", adminId)
                .update();
    }

    @Override
    public void registrarIngreso(UUID adminId) {
        jdbc.sql("UPDATE platform_admins SET failed_logins = 0, locked_until = NULL, last_login_at = now() WHERE id = :id")
                .param("id", adminId)
                .update();
    }

    @Override
    public Optional<PerfilAdmin> perfil(UUID adminId) {
        return jdbc.sql("SELECT id, name, email FROM platform_admins WHERE id = :id")
                .param("id", adminId)
                .query((rs, fila) -> new PerfilAdmin(rs.getObject("id", UUID.class), rs.getString("name"),
                        rs.getString("email")))
                .optional();
    }

    @Override
    public boolean crearSiNoExiste(String email, String nombre, String hashContrasenia) {
        return jdbc.sql("""
                        INSERT INTO platform_admins (email, name, password_hash) VALUES (:email, :nombre, :hash)
                        ON CONFLICT (email) DO NOTHING
                        """)
                .param("email", email)
                .param("nombre", nombre)
                .param("hash", hashContrasenia)
                .update() == 1;
    }

    @Override
    @Transactional
    public void crearSesion(UUID adminId, byte[] hashToken, Instant expira) {
        jdbc.sql("DELETE FROM admin_sessions WHERE admin_id = :admin AND (expires_at < now() OR revoked_at IS NOT NULL)")
                .param("admin", adminId)
                .update();
        jdbc.sql("INSERT INTO admin_sessions (admin_id, token_hash, expires_at) VALUES (:admin, :hash, :expira)")
                .param("admin", adminId)
                .param("hash", hashToken)
                .param("expira", expira.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<SesionAdmin> buscarSesionVigente(byte[] hashToken, Instant ahora) {
        return jdbc.sql("""
                        SELECT a.id
                        FROM admin_sessions s JOIN platform_admins a ON a.id = s.admin_id
                        WHERE s.token_hash = :hash AND s.revoked_at IS NULL AND s.expires_at > :ahora
                          AND a.status = 'ACTIVE'
                        """)
                .param("hash", hashToken)
                .param("ahora", ahora.atOffset(ZoneOffset.UTC))
                .query((rs, fila) -> new SesionAdmin(rs.getObject("id", UUID.class)))
                .optional();
    }

    @Override
    public void revocarSesion(byte[] hashToken) {
        jdbc.sql("UPDATE admin_sessions SET revoked_at = now() WHERE token_hash = :hash AND revoked_at IS NULL")
                .param("hash", hashToken)
                .update();
    }
}
