package com.facturacion.application.usecase;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.port.in.AutenticarApiKeyUseCase;
import com.facturacion.application.port.out.ApiKeyRepository;
import com.facturacion.application.port.out.ApiKeyRepository.ApiKeyRegistrada;
import com.facturacion.domain.certificado.Ambiente;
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
public class AutenticarApiKeyService implements AutenticarApiKeyUseCase {

    private static final Pattern FORMATO = Pattern.compile("sk_(test|live)_[A-Za-z0-9]{32,128}");

    private final ApiKeyRepository apiKeys;
    private final Clock clock;

    public AutenticarApiKeyService(ApiKeyRepository apiKeys, Clock clock) {
        this.apiKeys = apiKeys;
        this.clock = clock;
    }

    @Override
    public Optional<ContextoTenant> autenticar(String apiKey) {
        if (apiKey == null) {
            return Optional.empty();
        }
        Matcher formato = FORMATO.matcher(apiKey);
        if (!formato.matches()) {
            return Optional.empty();
        }
        Ambiente ambienteDelPrefijo = formato.group(1).equals("live") ? Ambiente.LIVE : Ambiente.TEST;

        Optional<ApiKeyRegistrada> registrada = apiKeys.buscarPorHash(sha256(apiKey))
                .filter(clave -> esValida(clave, ambienteDelPrefijo, clock.instant()));
        registrada.ifPresent(clave -> apiKeys.registrarUso(clave.id()));
        return registrada.map(clave -> new ContextoTenant(clave.tenantId(), clave.ambiente()));
    }

    private static boolean esValida(ApiKeyRegistrada clave, Ambiente ambienteDelPrefijo, Instant ahora) {
        return clave.revocadaEn() == null
                && (clave.expiraEn() == null || ahora.isBefore(clave.expiraEn()))
                && clave.tenantActivo()
                && clave.ambiente() == ambienteDelPrefijo;
    }

    static byte[] sha256(String valor) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
