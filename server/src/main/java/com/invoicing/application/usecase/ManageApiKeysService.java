package com.invoicing.application.usecase;

import com.invoicing.domain.message.Message;
import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageApiKeysUseCase;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.port.out.ApiKeyRepository;
import com.invoicing.domain.certificate.Environment;
import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;

public class ManageApiKeysService implements ManageApiKeysUseCase {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    /** 40 base-62 characters: about 238 bits of entropy. */
    private static final int RANDOM_LENGTH = 40;
    private static final int PREFIX_LENGTH = 12;

    private final ApiKeyRepository apiKeys;
    private final SecureRandom random = new SecureRandom();

    public ManageApiKeysService(ApiKeyRepository apiKeys) {
        this.apiKeys = apiKeys;
    }

    @Override
    public CreatedApiKey create(DashboardSession session, Environment environment, String name) {
        if (environment == null) {
            throw new InvalidDataException("environment", Message.of("environment.invalid"));
        }
        String finalName = name == null || name.isBlank()
                ? (environment == Environment.LIVE ? "Live key" : "Test key")
                : name.strip();
        if (finalName.length() > 60) {
            throw new InvalidDataException("name", Message.of("apiKey.name.tooLong"));
        }
        String secret = "sk_" + (environment == Environment.LIVE ? "live" : "test") + "_" + random();
        ApiKeySummary summary = apiKeys.save(session.tenantId(), environment, finalName,
                secret.substring(0, PREFIX_LENGTH), AuthenticateApiKeyService.sha256(secret));
        return new CreatedApiKey(summary, secret);
    }

    @Override
    public List<ApiKeySummary> list(DashboardSession session) {
        return apiKeys.list(session.tenantId());
    }

    @Override
    public ApiKeySummary revoke(DashboardSession session, UUID apiKeyId) {
        return apiKeys.revoke(session.tenantId(), apiKeyId)
                .orElseThrow(() -> new ResourceNotFoundException(Message.of("apiKey.notFound", apiKeyId)));
    }

    private String random() {
        StringBuilder text = new StringBuilder(RANDOM_LENGTH);
        for (int i = 0; i < RANDOM_LENGTH; i++) {
            text.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return text.toString();
    }
}
