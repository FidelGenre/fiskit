package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.ManageApiKeysUseCase.ApiKeySummary;
import com.invoicing.application.port.out.ApiKeyRepository;
import com.invoicing.domain.certificate.Environment;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AuthenticateApiKeyServiceTest {

    private static final String KEY = "sk_test_" + "a".repeat(32);
    private static final Instant NOW = Instant.parse("2026-11-07T15:00:00Z");
    private static final UUID TENANT = UUID.randomUUID();

    private ApiKeyRepository.ApiKeyRegistered registered =
            new ApiKeyRepository.ApiKeyRegistered(UUID.randomUUID(), TENANT, Environment.TEST, null, null, true);
    private final List<byte[]> hashesSearched = new ArrayList<>();
    private final List<UUID> uses = new ArrayList<>();

    private final AuthenticateApiKeyService service = new AuthenticateApiKeyService(new ApiKeyRepository() {
        @Override
        public Optional<ApiKeyRegistered> findByHash(byte[] hash) {
            hashesSearched.add(hash);
            return Arrays.equals(hash, AuthenticateApiKeyService.sha256(KEY)) ? Optional.of(registered) : Optional.empty();
        }

        @Override
        public void recordUsage(UUID apiKeyId) {
            uses.add(apiKeyId);
        }

        @Override
        public ApiKeySummary save(UUID tenantId, Environment environment, String name, String prefix, byte[] hash) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<ApiKeySummary> list(UUID tenantId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<ApiKeySummary> revoke(UUID tenantId, UUID apiKeyId) {
            throw new UnsupportedOperationException();
        }
    }, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void validKeyResolvesTenantAndEnvironmentAndRecordsUsage() {
        assertThat(service.authenticate(KEY)).contains(new TenantContext(TENANT, Environment.TEST));
        assertThat(uses).containsExactly(registered.id());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "sk_test_short", "pk_test_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            "sk_test_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa!", "sk_prod_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void invalidFormatNeverQueriesTheDatabase(String key) {
        assertThat(service.authenticate(key)).isEmpty();
        assertThat(hashesSearched).isEmpty();
    }

    @Test
    void missingKeyDoesNotAuthenticate() {
        assertThat(service.authenticate("sk_test_" + "b".repeat(32))).isEmpty();
    }

    @Test
    void revokedKeyDoesNotAuthenticate() {
        registered = withData(null, NOW.minusSeconds(1), true, Environment.TEST);

        assertThat(service.authenticate(KEY)).isEmpty();
        assertThat(uses).isEmpty();
    }

    @Test
    void expiredKeyDoesNotAuthenticate() {
        registered = withData(NOW, null, true, Environment.TEST);
        assertThat(service.authenticate(KEY)).isEmpty();

        registered = withData(NOW.plus(Duration.ofDays(1)), null, true, Environment.TEST);
        assertThat(service.authenticate(KEY)).isPresent();
    }

    @Test
    void suspendedTenantDoesNotAuthenticate() {
        registered = withData(null, null, false, Environment.TEST);

        assertThat(service.authenticate(KEY)).isEmpty();
    }

    @Test
    void prefixMustMatchTheStoredEnvironment() {
        registered = withData(null, null, true, Environment.LIVE);

        assertThat(service.authenticate(KEY)).isEmpty();
    }

    private ApiKeyRepository.ApiKeyRegistered withData(
            Instant expires, Instant revoked, boolean tenantActive, Environment environment) {
        return new ApiKeyRepository.ApiKeyRegistered(registered.id(), TENANT, environment, expires, revoked, tenantActive);
    }
}
