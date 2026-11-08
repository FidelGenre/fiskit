package com.invoicing.application.usecase;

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
    /** 40 caracteres de base 62: unos 238 bits de entropía. */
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
            throw new InvalidDataException("environment", "El ambiente debe ser test o live");
        }
        String finalName = name == null || name.isBlank()
                ? (environment == Environment.LIVE ? "Clave de producción" : "Clave de test")
                : name.strip();
        if (finalName.length() > 60) {
            throw new InvalidDataException("name", "El nombre admite hasta 60 caracteres");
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
                .orElseThrow(() -> new ResourceNotFoundException("No existe la API key " + apiKeyId));
    }

    private String random() {
        StringBuilder text = new StringBuilder(RANDOM_LENGTH);
        for (int i = 0; i < RANDOM_LENGTH; i++) {
            text.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return text.toString();
    }
}
