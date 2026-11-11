package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.domain.message.Messages;
import java.util.Locale;
import com.invoicing.application.port.in.ManageAccountUseCase.Profile;
import com.invoicing.application.port.out.EmailAlreadyRegisteredException;
import com.invoicing.application.port.out.UserRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * users and tenants have no RLS (login happens before the tenant is known): every query filters by
 * user explicitly.
 */
@Repository
public class UserJdbcRepository implements UserRepository {

    private final JdbcClient jdbc;

    public UserJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public Profile registerCompany(String company, String name, String email, String passwordHash, Locale locale) {
        UUID tenantId = jdbc.sql("INSERT INTO tenants (legal_name, contact_email) VALUES (:company, :email) RETURNING id")
                .param("company", company)
                .param("email", email)
                .query(UUID.class)
                .single();
        try {
            UUID userId = jdbc.sql("""
                            INSERT INTO users (tenant_id, email, name, password_hash, locale)
                            VALUES (:tenant, :email, :name, :hash, :locale)
                            RETURNING id
                            """)
                    .param("tenant", tenantId)
                    .param("email", email)
                    .param("name", name)
                    .param("hash", passwordHash)
                    .param("locale", locale.toLanguageTag())
                    .query(UUID.class)
                    .single();
            return new Profile(userId, name, email, tenantId, company, false, locale);
        } catch (DuplicateKeyException e) {
            // The transaction rolls back: the company is not created either
            throw new EmailAlreadyRegisteredException();
        }
    }

    @Override
    public Optional<LoginUser> findForLogin(String email) {
        return jdbc.sql("""
                        SELECT u.id, u.password_hash, u.locked_until,
                               (u.status = 'ACTIVE' AND t.status = 'ACTIVE') AS active
                        FROM users u JOIN tenants t ON t.id = u.tenant_id
                        WHERE u.email = :email
                        """)
                .param("email", email)
                .query((rs, row) -> {
                    OffsetDateTime blocked = rs.getObject("locked_until", OffsetDateTime.class);
                    return new LoginUser(rs.getObject("id", UUID.class), rs.getString("password_hash"),
                            rs.getBoolean("active"), blocked == null ? null : blocked.toInstant());
                })
                .optional();
    }

    @Override
    public void registerFailure(UUID userId, int maxFailures, Instant lockUntil) {
        // A single statement: increment and lock do not race between concurrent attempts
        jdbc.sql("""
                        UPDATE users SET
                            locked_until  = CASE WHEN failed_logins + 1 >= :maximum THEN :until ELSE locked_until END,
                            failed_logins = CASE WHEN failed_logins + 1 >= :maximum THEN 0 ELSE failed_logins + 1 END
                        WHERE id = :id
                        """)
                .param("maximum", maxFailures)
                .param("until", lockUntil.atOffset(ZoneOffset.UTC))
                .param("id", userId)
                .update();
    }

    @Override
    public void registerLogin(UUID userId, Locale locale) {
        jdbc.sql("""
                        UPDATE users SET failed_logins = 0, locked_until = NULL, last_login_at = now(), locale = :locale
                        WHERE id = :id
                        """)
                .param("locale", locale.toLanguageTag())
                .param("id", userId)
                .update();
    }

    @Override
    public Optional<Profile> profile(UUID userId) {
        return jdbc.sql(SELECT_PROFILE + " WHERE u.id = :id")
                .param("id", userId)
                .query(UserJdbcRepository::profile)
                .optional();
    }

    @Override
    public Optional<Profile> activeProfileByEmail(String email) {
        return jdbc.sql(SELECT_PROFILE + " WHERE u.email = :email AND u.status = 'ACTIVE' AND t.status = 'ACTIVE'")
                .param("email", email)
                .query(UserJdbcRepository::profile)
                .optional();
    }

    @Override
    public List<Profile> activeProfilesOfCompany(UUID tenantId) {
        return jdbc.sql(SELECT_PROFILE + " WHERE u.tenant_id = :tenantId AND u.status = 'ACTIVE' AND t.status = 'ACTIVE'")
                .param("tenantId", tenantId)
                .query(UserJdbcRepository::profile)
                .list();
    }

    @Override
    public void markEmailVerified(UUID userId) {
        // Keeps the first date if already verified
        jdbc.sql("UPDATE users SET email_verified_at = coalesce(email_verified_at, now()) WHERE id = :id")
                .param("id", userId)
                .update();
    }

    @Override
    public void changePassword(UUID userId, String passwordHash) {
        jdbc.sql("""
                        UPDATE users SET password_hash = :hash, failed_logins = 0, locked_until = NULL
                        WHERE id = :id
                        """)
                .param("hash", passwordHash)
                .param("id", userId)
                .update();
    }

    @Override
    public void updateNames(UUID userId, UUID tenantId, String name, String company) {
        jdbc.sql("UPDATE users SET name = :name WHERE id = :id").param("name", name).param("id", userId).update();
        jdbc.sql("UPDATE tenants SET legal_name = :company WHERE id = :id")
                .param("company", company)
                .param("id", tenantId)
                .update();
    }

    private static final String SELECT_PROFILE = """
            SELECT u.id, u.name, u.email, u.tenant_id, t.legal_name, u.email_verified_at IS NOT NULL AS verified, u.locale
            FROM users u JOIN tenants t ON t.id = u.tenant_id""";

    private static Profile profile(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Profile(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("email"),
                rs.getObject("tenant_id", UUID.class), rs.getString("legal_name"), rs.getBoolean("verified"),
                Messages.supported(rs.getString("locale")));
    }
}
