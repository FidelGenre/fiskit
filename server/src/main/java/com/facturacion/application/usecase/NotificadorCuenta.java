package com.facturacion.application.usecase;

import com.facturacion.application.port.in.GestionarCuentaUseCase.Perfil;
import com.facturacion.application.port.out.BandejaEmailPort;
import com.facturacion.application.port.out.TokenEmailRepository;
import com.facturacion.application.port.out.TokenEmailRepository.Proposito;
import java.time.Clock;
import java.time.Duration;

/**
 * Crea los enlaces de un solo uso y encola los emails de la cuenta.
 *
 * <p>Creates single-use links and enqueues account emails.
 */
public class NotificadorCuenta {

    static final Duration VIGENCIA_VERIFICACION = Duration.ofHours(48);
    static final Duration VIGENCIA_RESTABLECIMIENTO = Duration.ofHours(1);
    private static final String PREFIJO_VERIFICACION = "vfy_";
    private static final String PREFIJO_RESTABLECIMIENTO = "rst_";

    private final TokenEmailRepository tokens;
    private final BandejaEmailPort bandeja;
    private final PlantillasEmail plantillas;
    private final Clock clock;

    public NotificadorCuenta(TokenEmailRepository tokens, BandejaEmailPort bandeja, PlantillasEmail plantillas,
            Clock clock) {
        this.tokens = tokens;
        this.bandeja = bandeja;
        this.plantillas = plantillas;
        this.clock = clock;
    }

    void enviarVerificacion(Perfil perfil) {
        String token = TokensAleatorios.nuevo(PREFIJO_VERIFICACION);
        tokens.crear(perfil.usuarioId(), Proposito.VERIFICAR_EMAIL, AutenticarApiKeyService.sha256(token),
                clock.instant().plus(VIGENCIA_VERIFICACION));
        bandeja.encolar(plantillas.verificacion(perfil.email(), perfil.nombre(), token));
    }

    void enviarRestablecimiento(Perfil perfil) {
        String token = TokensAleatorios.nuevo(PREFIJO_RESTABLECIMIENTO);
        tokens.crear(perfil.usuarioId(), Proposito.RESTABLECER_CONTRASENIA, AutenticarApiKeyService.sha256(token),
                clock.instant().plus(VIGENCIA_RESTABLECIMIENTO));
        bandeja.encolar(plantillas.restablecimiento(perfil.email(), perfil.nombre(), token));
    }

    void avisarContraseniaCambiada(Perfil perfil) {
        bandeja.encolar(plantillas.contraseniaCambiada(perfil.email(), perfil.nombre()));
    }
}
