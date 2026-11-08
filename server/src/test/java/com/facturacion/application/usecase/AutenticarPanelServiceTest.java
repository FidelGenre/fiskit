package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.out.SesionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AutenticarPanelServiceTest {

    private static final String TOKEN = "t".repeat(40);
    private static final String SESION_VALIDA = "ses_valida";
    private static final SesionPanel SESION = new SesionPanel(UUID.randomUUID(), UUID.randomUUID());

    /** Solo reconoce el hash de SESION_VALIDA: prueba que se busca por hash y no por el token en claro. */
    private final SesionRepository sesiones = new SesionRepository() {
        @Override
        public void crear(UUID usuarioId, byte[] hashToken, Instant expira) {
        }

        @Override
        public Optional<SesionPanel> buscarVigente(byte[] hashToken, Instant ahora) {
            return Arrays.equals(hashToken, AutenticarApiKeyService.sha256(SESION_VALIDA))
                    ? Optional.of(SESION)
                    : Optional.empty();
        }

        @Override
        public void revocar(byte[] hashToken) {
        }

        @Override
        public void revocarTodas(UUID usuarioId) {
        }
    };

    private final AutenticarPanelService servicio = new AutenticarPanelService(sesiones, Clock.systemUTC(), TOKEN);

    @Test
    void validaElTokenInterno() {
        assertThat(servicio.tokenInternoValido(TOKEN)).isTrue();
        assertThat(servicio.tokenInternoValido("t".repeat(39) + "x")).isFalse();
        assertThat(servicio.tokenInternoValido(null)).isFalse();
    }

    @Test
    void resuelveLaSesionPorElHashDelToken() {
        assertThat(servicio.sesion(SESION_VALIDA)).contains(SESION);
        assertThat(servicio.sesion("ses_otra")).isEmpty();
        assertThat(servicio.sesion(null)).isEmpty();
        assertThat(servicio.sesion("")).isEmpty();
        assertThat(servicio.sesion("x".repeat(500))).isEmpty();
    }

    @Test
    void noArrancaConUnTokenCorto() {
        assertThatThrownBy(() -> new AutenticarPanelService(sesiones, Clock.systemUTC(), "corto"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
