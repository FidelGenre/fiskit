package com.facturacion.infrastructure.persistence.adapter;

import com.facturacion.application.port.in.GestionarCuentaUseCase.Perfil;
import com.facturacion.application.port.out.EmailYaRegistradoException;
import com.facturacion.application.port.out.UsuarioRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * users y tenants no tienen RLS (el login ocurre antes de conocer el tenant): cada consulta filtra
 * por usuario de forma explícita.
 *
 * <p>users and tenants have no RLS (login happens before the tenant is known): every query filters
 * by user explicitly.
 */
@Repository
public class UsuarioJdbcRepository implements UsuarioRepository {

    private final JdbcClient jdbc;

    public UsuarioJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public Perfil registrarEmpresa(String empresa, String nombre, String email, String hashContrasenia) {
        UUID tenantId = jdbc.sql("INSERT INTO tenants (legal_name, contact_email) VALUES (:empresa, :email) RETURNING id")
                .param("empresa", empresa)
                .param("email", email)
                .query(UUID.class)
                .single();
        try {
            UUID usuarioId = jdbc.sql("""
                            INSERT INTO users (tenant_id, email, name, password_hash)
                            VALUES (:tenant, :email, :nombre, :hash)
                            RETURNING id
                            """)
                    .param("tenant", tenantId)
                    .param("email", email)
                    .param("nombre", nombre)
                    .param("hash", hashContrasenia)
                    .query(UUID.class)
                    .single();
            return new Perfil(usuarioId, nombre, email, tenantId, empresa, false);
        } catch (DuplicateKeyException e) {
            // La transacción se revierte: tampoco queda creada la empresa
            // The transaction rolls back: the company is not created either
            throw new EmailYaRegistradoException();
        }
    }

    @Override
    public Optional<UsuarioParaIngreso> buscarParaIngreso(String email) {
        return jdbc.sql("""
                        SELECT u.id, u.password_hash, u.locked_until,
                               (u.status = 'ACTIVE' AND t.status = 'ACTIVE') AS activo
                        FROM users u JOIN tenants t ON t.id = u.tenant_id
                        WHERE u.email = :email
                        """)
                .param("email", email)
                .query((rs, fila) -> {
                    OffsetDateTime bloqueado = rs.getObject("locked_until", OffsetDateTime.class);
                    return new UsuarioParaIngreso(rs.getObject("id", UUID.class), rs.getString("password_hash"),
                            rs.getBoolean("activo"), bloqueado == null ? null : bloqueado.toInstant());
                })
                .optional();
    }

    @Override
    public void registrarFallo(UUID usuarioId, int maximoFallos, Instant bloquearHasta) {
        // Una sola sentencia: el incremento y el bloqueo no se pisan entre intentos simultáneos
        // A single statement: increment and lock do not race between concurrent attempts
        jdbc.sql("""
                        UPDATE users SET
                            locked_until  = CASE WHEN failed_logins + 1 >= :maximo THEN :hasta ELSE locked_until END,
                            failed_logins = CASE WHEN failed_logins + 1 >= :maximo THEN 0 ELSE failed_logins + 1 END
                        WHERE id = :id
                        """)
                .param("maximo", maximoFallos)
                .param("hasta", bloquearHasta.atOffset(ZoneOffset.UTC))
                .param("id", usuarioId)
                .update();
    }

    @Override
    public void registrarIngreso(UUID usuarioId) {
        jdbc.sql("UPDATE users SET failed_logins = 0, locked_until = NULL, last_login_at = now() WHERE id = :id")
                .param("id", usuarioId)
                .update();
    }

    @Override
    public Optional<Perfil> perfil(UUID usuarioId) {
        return jdbc.sql(SELECT_PERFIL + " WHERE u.id = :id")
                .param("id", usuarioId)
                .query(UsuarioJdbcRepository::perfil)
                .optional();
    }

    @Override
    public Optional<Perfil> perfilActivoPorEmail(String email) {
        return jdbc.sql(SELECT_PERFIL + " WHERE u.email = :email AND u.status = 'ACTIVE' AND t.status = 'ACTIVE'")
                .param("email", email)
                .query(UsuarioJdbcRepository::perfil)
                .optional();
    }

    @Override
    public void marcarEmailVerificado(UUID usuarioId) {
        // Conserva la primera fecha si ya estaba verificado / Keeps the first date if already verified
        jdbc.sql("UPDATE users SET email_verified_at = coalesce(email_verified_at, now()) WHERE id = :id")
                .param("id", usuarioId)
                .update();
    }

    @Override
    public void cambiarContrasenia(UUID usuarioId, String hashContrasenia) {
        jdbc.sql("""
                        UPDATE users SET password_hash = :hash, failed_logins = 0, locked_until = NULL
                        WHERE id = :id
                        """)
                .param("hash", hashContrasenia)
                .param("id", usuarioId)
                .update();
    }

    private static final String SELECT_PERFIL = """
            SELECT u.id, u.name, u.email, u.tenant_id, t.legal_name, u.email_verified_at IS NOT NULL AS verificado
            FROM users u JOIN tenants t ON t.id = u.tenant_id""";

    private static Perfil perfil(java.sql.ResultSet rs, int fila) throws java.sql.SQLException {
        return new Perfil(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("email"),
                rs.getObject("tenant_id", UUID.class), rs.getString("legal_name"), rs.getBoolean("verificado"));
    }
}
