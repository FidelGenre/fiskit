package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.command.AdminSession;
import com.invoicing.application.port.in.PlatformAdminUseCase.AdminProfile;
import com.invoicing.application.port.out.AdminRepository;
import com.invoicing.application.port.out.UserRepository.LoginUser;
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
    public Optional<LoginUser> findForLogin(String email) {
        return jdbc.sql("SELECT id, password_hash, locked_until, status = 'ACTIVE' AS active FROM platform_admins WHERE email = :email")
                .param("email", email)
                .query((rs, row) -> {
                    OffsetDateTime blocked = rs.getObject("locked_until", OffsetDateTime.class);
                    return new LoginUser(rs.getObject("id", UUID.class), rs.getString("password_hash"),
                            rs.getBoolean("active"), blocked == null ? null : blocked.toInstant());
                })
                .optional();
    }

    @Override
    public void registerFailure(UUID adminId, int maxFailures, Instant lockUntil) {
        jdbc.sql("""
                        UPDATE platform_admins SET
                            locked_until  = CASE WHEN failed_logins + 1 >= :maximum THEN :until ELSE locked_until END,
                            failed_logins = CASE WHEN failed_logins + 1 >= :maximum THEN 0 ELSE failed_logins + 1 END
                        WHERE id = :id
                        """)
                .param("maximum", maxFailures)
                .param("until", lockUntil.atOffset(ZoneOffset.UTC))
                .param("id", adminId)
                .update();
    }

    @Override
    public void registerLogin(UUID adminId) {
        jdbc.sql("UPDATE platform_admins SET failed_logins = 0, locked_until = NULL, last_login_at = now() WHERE id = :id")
                .param("id", adminId)
                .update();
    }

    @Override
    public Optional<AdminProfile> profile(UUID adminId) {
        return jdbc.sql("SELECT id, name, email FROM platform_admins WHERE id = :id")
                .param("id", adminId)
                .query((rs, row) -> new AdminProfile(rs.getObject("id", UUID.class), rs.getString("name"),
                        rs.getString("email")))
                .optional();
    }

    @Override
    public boolean createIfMissing(String email, String name, String passwordHash) {
        return jdbc.sql("""
                        INSERT INTO platform_admins (email, name, password_hash) VALUES (:email, :name, :hash)
                        ON CONFLICT (email) DO NOTHING
                        """)
                .param("email", email)
                .param("name", name)
                .param("hash", passwordHash)
                .update() == 1;
    }

    @Override
    @Transactional
    public void createSession(UUID adminId, byte[] hashToken, Instant expires) {
        jdbc.sql("DELETE FROM admin_sessions WHERE admin_id = :admin AND (expires_at < now() OR revoked_at IS NOT NULL)")
                .param("admin", adminId)
                .update();
        jdbc.sql("INSERT INTO admin_sessions (admin_id, token_hash, expires_at) VALUES (:admin, :hash, :expires)")
                .param("admin", adminId)
                .param("hash", hashToken)
                .param("expires", expires.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<AdminSession> findValidSession(byte[] hashToken, Instant now) {
        return jdbc.sql("""
                        SELECT a.id
                        FROM admin_sessions s JOIN platform_admins a ON a.id = s.admin_id
                        WHERE s.token_hash = :hash AND s.revoked_at IS NULL AND s.expires_at > :now
                          AND a.status = 'ACTIVE'
                        """)
                .param("hash", hashToken)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> new AdminSession(rs.getObject("id", UUID.class)))
                .optional();
    }

    @Override
    public void revokeSession(byte[] hashToken) {
        jdbc.sql("UPDATE admin_sessions SET revoked_at = now() WHERE token_hash = :hash AND revoked_at IS NULL")
                .param("hash", hashToken)
                .update();
    }
}
