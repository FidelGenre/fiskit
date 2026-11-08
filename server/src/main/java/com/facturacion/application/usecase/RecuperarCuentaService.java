package com.facturacion.application.usecase;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.RecuperarCuentaUseCase;
import com.facturacion.application.port.in.TokenInvalidoException;
import com.facturacion.application.port.out.HashContraseniaPort;
import com.facturacion.application.port.out.SesionRepository;
import com.facturacion.application.port.out.TokenEmailRepository;
import com.facturacion.application.port.out.TokenEmailRepository.Proposito;
import com.facturacion.application.port.out.UsuarioRepository;
import java.time.Clock;
import java.util.UUID;

/**
 * Verificación del email y recuperación de la contraseña.
 *
 * <p>Email verification and password reset.
 */
public class RecuperarCuentaService implements RecuperarCuentaUseCase {

    /** Los tokens que emitimos miden 47 caracteres; algo mucho más largo no puede ser válido. */
    private static final int LARGO_MAXIMO_TOKEN = 128;

    private final UsuarioRepository usuarios;
    private final SesionRepository sesiones;
    private final TokenEmailRepository tokens;
    private final HashContraseniaPort hash;
    private final NotificadorCuenta notificador;
    private final Clock clock;

    public RecuperarCuentaService(UsuarioRepository usuarios, SesionRepository sesiones, TokenEmailRepository tokens,
            HashContraseniaPort hash, NotificadorCuenta notificador, Clock clock) {
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.tokens = tokens;
        this.hash = hash;
        this.notificador = notificador;
        this.clock = clock;
    }

    @Override
    public void verificarEmail(String token) {
        UUID usuarioId = consumir(Proposito.VERIFICAR_EMAIL, token);
        usuarios.marcarEmailVerificado(usuarioId);
    }

    @Override
    public void reenviarVerificacion(SesionPanel sesion) {
        usuarios.perfil(sesion.usuarioId())
                .filter(perfil -> !perfil.emailVerificado())
                .ifPresent(notificador::enviarVerificacion);
    }

    @Override
    public void solicitarRestablecimiento(String email) {
        String normalizado = GestionarCuentaService.normalizar(email);
        if (normalizado.isEmpty() || normalizado.length() > 254) {
            return;
        }
        usuarios.perfilActivoPorEmail(normalizado).ifPresent(notificador::enviarRestablecimiento);
    }

    @Override
    public void restablecerContrasenia(String token, String contraseniaNueva) {
        // Primero la contraseña: si no es válida, el enlace sigue sirviendo para otro intento
        // Password first: if invalid, the link remains usable for another try
        GestionarCuentaService.validarContrasenia(contraseniaNueva);
        UUID usuarioId = consumir(Proposito.RESTABLECER_CONTRASENIA, token);
        usuarios.cambiarContrasenia(usuarioId, hash.hashear(contraseniaNueva));
        // Quien tenía la contraseña vieja (o una sesión robada) queda afuera
        // Whoever had the old password (or a stolen session) is logged out
        sesiones.revocarTodas(usuarioId);
        // Recibir el enlace prueba que el email es de la persona
        // Receiving the link proves the email belongs to the person
        usuarios.marcarEmailVerificado(usuarioId);
        usuarios.perfil(usuarioId).ifPresent(notificador::avisarContraseniaCambiada);
    }

    private UUID consumir(Proposito proposito, String token) {
        if (token == null || token.isBlank() || token.length() > LARGO_MAXIMO_TOKEN) {
            throw new TokenInvalidoException();
        }
        return tokens.consumir(proposito, AutenticarApiKeyService.sha256(token.strip()), clock.instant())
                .orElseThrow(TokenInvalidoException::new);
    }
}
