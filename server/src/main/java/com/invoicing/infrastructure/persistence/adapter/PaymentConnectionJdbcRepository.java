package com.invoicing.infrastructure.persistence.adapter;

import com.invoicing.application.port.out.PaymentConnectionRepository;
import com.invoicing.application.port.out.SellerPaymentsPort.Tokens;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.infrastructure.crypto.AesGcmCipher;
import com.invoicing.infrastructure.crypto.KeyWrapper;
import com.invoicing.infrastructure.crypto.KeyWrapper.WrappedDek;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * payment_connections. Each row has its own data key, wrapped by the master key; the tokens are encrypted
 * with it and bound to the row (tenant and column), so a ciphertext copied elsewhere does not decrypt.
 */
@Repository
@org.springframework.context.annotation.Primary
public class PaymentConnectionJdbcRepository implements PaymentConnectionRepository {

    /** The provider whose rows this repository reads and writes: Mercado Pago here, others in subclasses. */
    private final String provider;
    private static final String COLUMNS = """
            tenant_id, account_id, environment, access_token_ciphertext, refresh_token_ciphertext, wrapped_dek,
            kek_id, expires_at, voucher_type, vat_rate, concept, enabled, skip_transfers, created_at
            """;

    private final JdbcClient jdbc;
    private final KeyWrapper keys;
    private final AesGcmCipher cipher;
    private final SecureRandom random = new SecureRandom();

    @org.springframework.beans.factory.annotation.Autowired
    public PaymentConnectionJdbcRepository(JdbcClient jdbc, KeyWrapper keys, AesGcmCipher cipher) {
        this(jdbc, keys, cipher, "MERCADOPAGO");
    }

    protected PaymentConnectionJdbcRepository(JdbcClient jdbc, KeyWrapper keys, AesGcmCipher cipher, String provider) {
        this.provider = provider;
        this.jdbc = jdbc;
        this.keys = keys;
        this.cipher = cipher;
    }

    @Override
    public void save(UUID tenantId, Environment environment, Tokens tokens) {
        byte[] dek = new byte[32];
        random.nextBytes(dek);
        WrappedDek wrapped = keys.wrap(dek);
        try {
            jdbc.sql("""
                            INSERT INTO payment_connections (tenant_id, provider, account_id, environment,
                                access_token_ciphertext, refresh_token_ciphertext, wrapped_dek, kek_id, expires_at)
                            VALUES (:tenantId, :provider, :account, :environment, :access, :refresh, :dek, :kek, :expires)
                            ON CONFLICT (tenant_id, provider) DO UPDATE SET account_id = EXCLUDED.account_id,
                                environment = EXCLUDED.environment,
                                access_token_ciphertext = EXCLUDED.access_token_ciphertext,
                                refresh_token_ciphertext = EXCLUDED.refresh_token_ciphertext,
                                wrapped_dek = EXCLUDED.wrapped_dek, kek_id = EXCLUDED.kek_id,
                                expires_at = EXCLUDED.expires_at, updated_at = now()
                            """)
                    .param("tenantId", tenantId)
                    .param("provider", provider)
                    .param("account", tokens.accountId())
                    .param("environment", environment.name())
                    .param("access", encrypt(tenantId, "access", tokens.accessToken(), dek))
                    .param("refresh", encrypt(tenantId, "refresh", tokens.refreshToken(), dek))
                    .param("dek", wrapped.value())
                    .param("kek", wrapped.kekId())
                    .param("expires", offset(tokens.expiresAt()))
                    .update();
        } finally {
            Arrays.fill(dek, (byte) 0);
        }
    }

    @Override
    public Optional<Connection> find(UUID tenantId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM payment_connections WHERE tenant_id = :tenantId AND provider = :provider")
                .param("tenantId", tenantId)
                .param("provider", provider)
                .query(this::map)
                .optional();
    }

    @Override
    public Optional<Connection> findByAccount(String accountId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM payment_connections WHERE provider = :provider AND account_id = :account")
                .param("provider", provider)
                .param("account", accountId)
                .query(this::map)
                .optional();
    }

    @Override
    public java.util.List<Connection> enabled() {
        return jdbc.sql("SELECT " + COLUMNS + " FROM payment_connections WHERE provider = :provider AND enabled")
                .param("provider", provider)
                .query(this::map)
                .list();
    }

    @Override
    public void updateTokens(UUID tenantId, Tokens tokens) {
        find(tenantId).ifPresent(connection -> save(tenantId, connection.environment(), tokens));
    }

    @Override
    public void updateSettings(UUID tenantId, Environment environment, Settings settings) {
        jdbc.sql("""
                        UPDATE payment_connections SET environment = :environment, voucher_type = :type,
                            vat_rate = :rate, concept = :concept, enabled = :enabled, skip_transfers = :skipTransfers,
                            updated_at = now()
                        WHERE tenant_id = :tenantId AND provider = :provider
                        """)
                .param("environment", environment.name())
                .param("type", settings.type().name())
                .param("rate", settings.vatRate() == null ? null : settings.vatRate().percentage().stripTrailingZeros().toPlainString())
                .param("concept", settings.concept().name())
                .param("enabled", settings.enabled())
                .param("skipTransfers", settings.skipTransfers())
                .param("tenantId", tenantId)
                .param("provider", provider)
                .update();
    }

    @Override
    public void delete(UUID tenantId) {
        jdbc.sql("DELETE FROM payment_connections WHERE tenant_id = :tenantId AND provider = :provider")
                .param("tenantId", tenantId)
                .param("provider", provider)
                .update();
    }

    private Connection map(ResultSet rs, int row) throws SQLException {
        UUID tenantId = rs.getObject("tenant_id", UUID.class);
        byte[] dek = keys.unwrap(rs.getBytes("wrapped_dek"), rs.getString("kek_id"));
        try {
            OffsetDateTime expires = rs.getObject("expires_at", OffsetDateTime.class);
            Tokens tokens = new Tokens(rs.getString("account_id"),
                    decrypt(tenantId, "access", rs.getBytes("access_token_ciphertext"), dek),
                    decrypt(tenantId, "refresh", rs.getBytes("refresh_token_ciphertext"), dek),
                    expires == null ? null : expires.toInstant());
            String rate = rs.getString("vat_rate");
            Settings settings = new Settings(VoucherKind.valueOf(rs.getString("voucher_type")),
                    rate == null ? null : Arrays.stream(VatRateKind.values())
                            .filter(kind -> kind.percentage().compareTo(new java.math.BigDecimal(rate)) == 0)
                            .findFirst().orElse(null),
                    InvoiceConcept.valueOf(rs.getString("concept")), rs.getBoolean("enabled"),
                    rs.getBoolean("skip_transfers"));
            return new Connection(tenantId, rs.getString("account_id"), Environment.valueOf(rs.getString("environment")),
                    tokens, settings, rs.getObject("created_at", OffsetDateTime.class).toInstant());
        } finally {
            Arrays.fill(dek, (byte) 0);
        }
    }

    private byte[] encrypt(UUID tenantId, String column, String value, byte[] dek) {
        return value == null ? null
                : cipher.encrypt(value.getBytes(StandardCharsets.UTF_8), dek, context(tenantId, column));
    }

    private String decrypt(UUID tenantId, String column, byte[] value, byte[] dek) {
        return value == null ? null
                : new String(cipher.decrypt(value, dek, context(tenantId, column)), StandardCharsets.UTF_8);
    }

    private static byte[] context(UUID tenantId, String column) {
        return ("payment_connections:" + tenantId + ":" + column).getBytes(StandardCharsets.UTF_8);
    }

    private static OffsetDateTime offset(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
