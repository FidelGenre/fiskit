package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.port.in.GestionarApiKeysUseCase.ApiKeyResumen;
import com.facturacion.application.port.out.ApiKeyRepository;
import com.facturacion.domain.certificado.Ambiente;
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

class AutenticarApiKeyServiceTest {

    private static final String CLAVE = "sk_test_" + "a".repeat(32);
    private static final Instant AHORA = Instant.parse("2026-11-07T15:00:00Z");
    private static final UUID TENANT = UUID.randomUUID();

    private ApiKeyRepository.ApiKeyRegistrada registrada =
            new ApiKeyRepository.ApiKeyRegistrada(UUID.randomUUID(), TENANT, Ambiente.TEST, null, null, true);
    private final List<byte[]> hashesBuscados = new ArrayList<>();
    private final List<UUID> usos = new ArrayList<>();

    private final AutenticarApiKeyService servicio = new AutenticarApiKeyService(new ApiKeyRepository() {
        @Override
        public Optional<ApiKeyRegistrada> buscarPorHash(byte[] hash) {
            hashesBuscados.add(hash);
            return Arrays.equals(hash, AutenticarApiKeyService.sha256(CLAVE)) ? Optional.of(registrada) : Optional.empty();
        }

        @Override
        public void registrarUso(UUID apiKeyId) {
            usos.add(apiKeyId);
        }

        @Override
        public ApiKeyResumen guardar(UUID tenantId, Ambiente ambiente, String nombre, String prefijo, byte[] hash) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<ApiKeyResumen> listar(UUID tenantId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<ApiKeyResumen> revocar(UUID tenantId, UUID apiKeyId) {
            throw new UnsupportedOperationException();
        }
    }, Clock.fixed(AHORA, ZoneOffset.UTC));

    @Test
    void unaClaveVigenteResuelveTenantYAmbienteYRegistraElUso() {
        assertThat(servicio.autenticar(CLAVE)).contains(new ContextoTenant(TENANT, Ambiente.TEST));
        assertThat(usos).containsExactly(registrada.id());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "sk_test_corta", "pk_test_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            "sk_test_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa!", "sk_prod_aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void unFormatoInvalidoNiSiquieraConsultaLaBase(String clave) {
        assertThat(servicio.autenticar(clave)).isEmpty();
        assertThat(hashesBuscados).isEmpty();
    }

    @Test
    void unaClaveInexistenteNoAutentica() {
        assertThat(servicio.autenticar("sk_test_" + "b".repeat(32))).isEmpty();
    }

    @Test
    void unaClaveRevocadaNoAutentica() {
        registrada = conDatos(null, AHORA.minusSeconds(1), true, Ambiente.TEST);

        assertThat(servicio.autenticar(CLAVE)).isEmpty();
        assertThat(usos).isEmpty();
    }

    @Test
    void unaClaveVencidaNoAutentica() {
        registrada = conDatos(AHORA, null, true, Ambiente.TEST);
        assertThat(servicio.autenticar(CLAVE)).isEmpty();

        registrada = conDatos(AHORA.plus(Duration.ofDays(1)), null, true, Ambiente.TEST);
        assertThat(servicio.autenticar(CLAVE)).isPresent();
    }

    @Test
    void unTenantSuspendidoNoAutentica() {
        registrada = conDatos(null, null, false, Ambiente.TEST);

        assertThat(servicio.autenticar(CLAVE)).isEmpty();
    }

    @Test
    void elPrefijoDebeCoincidirConElAmbienteRegistrado() {
        registrada = conDatos(null, null, true, Ambiente.LIVE);

        assertThat(servicio.autenticar(CLAVE)).isEmpty();
    }

    private ApiKeyRepository.ApiKeyRegistrada conDatos(
            Instant expira, Instant revocada, boolean tenantActivo, Ambiente ambiente) {
        return new ApiKeyRepository.ApiKeyRegistrada(registrada.id(), TENANT, ambiente, expira, revocada, tenantActivo);
    }
}
