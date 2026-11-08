package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.AuthenticateApiKeyUseCase;
import com.invoicing.application.port.out.ApiKeyRepository;
import com.invoicing.application.port.out.ApiKeyRepository.ApiKeyRegistered;
import com.invoicing.domain.certificate.Environment;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Valida claves con formato sk_test_... o sk_live_..., como Stripe. Basta SHA-256 sin sal: la
 * clave es aleatoria y de alta entropía, no una contraseña elegida por una persona.
 */
public class AuthenticateApiKeyService implements AuthenticateApiKeyUseCase {

    private static final Pattern FORMAT = Pattern.compile("sk_(test|live)_[A-Za-z0-9]{32,128}");

    private final ApiKeyRepository apiKeys;
    private final Clock clock;

    public AuthenticateApiKeyService(ApiKeyRepository apiKeys, Clock clock) {
        this.apiKeys = apiKeys;
        this.clock = clock;
    }

    @Override
    public Optional<TenantContext> authenticate(String apiKey) {
        if (apiKey == null) {
            return Optional.empty();
        }
        Matcher format = FORMAT.matcher(apiKey);
        if (!format.matches()) {
            return Optional.empty();
        }
        Environment environmentFromPrefix = format.group(1).equals("live") ? Environment.LIVE : Environment.TEST;

        Optional<ApiKeyRegistered> registered = apiKeys.findByHash(sha256(apiKey))
                .filter(key -> isValid(key, environmentFromPrefix, clock.instant()));
        registered.ifPresent(key -> apiKeys.recordUsage(key.id()));
        return registered.map(key -> new TenantContext(key.tenantId(), key.environment()));
    }

    private static boolean isValid(ApiKeyRegistered key, Environment environmentFromPrefix, Instant now) {
        return key.revokedAt() == null
                && (key.expiresAt() == null || now.isBefore(key.expiresAt()))
                && key.tenantActive()
                && key.environment() == environmentFromPrefix;
    }

    static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
