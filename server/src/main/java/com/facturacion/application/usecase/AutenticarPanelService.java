package com.facturacion.application.usecase;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.AutenticarPanelUseCase;
import com.facturacion.application.port.out.SesionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Optional;

public class AutenticarPanelService implements AutenticarPanelUseCase {

    private static final int LARGO_MINIMO_TOKEN = 32;
    /** Los tokens que emitimos miden 47 caracteres; algo mucho más largo no puede ser válido. */
    private static final int LARGO_MAXIMO_SESION = 128;

    private final SesionRepository sesiones;
    private final Clock clock;
    private final byte[] tokenEsperado;

    public AutenticarPanelService(SesionRepository sesiones, Clock clock, String tokenEsperado) {
        if (tokenEsperado == null || tokenEsperado.length() < LARGO_MINIMO_TOKEN) {
            throw new IllegalArgumentException("El token interno debe tener al menos 32 caracteres");
        }
        this.sesiones = sesiones;
        this.clock = clock;
        this.tokenEsperado = tokenEsperado.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public boolean tokenInternoValido(String tokenInterno) {
        // Comparación en tiempo constante: no revela cuántos caracteres coinciden
        // Constant-time comparison: does not reveal how many characters match
        return tokenInterno != null
                && MessageDigest.isEqual(tokenEsperado, tokenInterno.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Optional<SesionPanel> sesion(String tokenSesion) {
        if (tokenSesion == null || tokenSesion.isEmpty() || tokenSesion.length() > LARGO_MAXIMO_SESION) {
            return Optional.empty();
        }
        // Se busca por hash: el token en claro nunca toca la base
        return sesiones.buscarVigente(AutenticarApiKeyService.sha256(tokenSesion), clock.instant());
    }
}
