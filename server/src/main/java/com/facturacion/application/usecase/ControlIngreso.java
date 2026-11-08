package com.facturacion.application.usecase;

import com.facturacion.application.port.in.CredencialesInvalidasException;
import com.facturacion.application.port.in.CuentaBloqueadaException;
import com.facturacion.application.port.out.HashContraseniaPort;
import com.facturacion.application.port.out.UsuarioRepository.UsuarioParaIngreso;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Verificación de email y contraseña con bloqueo por fuerza bruta. La usan el login de las empresas
 * y el de los admins, así ambos se protegen igual.
 *
 * <p>Email and password check with brute-force lockout, shared by company and admin logins.
 */
final class ControlIngreso {

    /** Intentos fallidos seguidos antes de bloquear. / Failed attempts in a row before locking. */
    static final int MAXIMO_FALLOS = 5;
    static final Duration DURACION_BLOQUEO = Duration.ofMinutes(15);

    private final HashContraseniaPort hash;
    private final Clock clock;
    /**
     * Hash de una contraseña que nadie conoce. Si el email no existe se verifica contra este, así la
     * respuesta tarda lo mismo y no revela qué emails tienen cuenta.
     *
     * <p>Hash of a password nobody knows. Unknown emails are checked against it so the response time
     * does not reveal which emails are registered.
     */
    private final String hashFicticio;

    ControlIngreso(HashContraseniaPort hash, Clock clock) {
        this.hash = hash;
        this.clock = clock;
        this.hashFicticio = hash.hashear(TokensAleatorios.nuevo(""));
    }

    /**
     * @param encontrado la cuenta del email, si existe
     * @param fallos guarda un intento fallido (y bloquea al llegar al máximo)
     * @return el id de la cuenta si la contraseña es correcta y la cuenta está activa
     * @throws CredencialesInvalidasException si no coincide o la cuenta está inactiva (no dice cuál)
     * @throws CuentaBloqueadaException mientras dure el bloqueo
     */
    UUID verificar(Optional<UsuarioParaIngreso> encontrado, String contrasenia, RegistroFallos fallos) {
        String clave = contrasenia == null ? "" : contrasenia;
        if (encontrado.isEmpty()) {
            hash.coincide(clave, hashFicticio);
            throw new CredencialesInvalidasException();
        }
        UsuarioParaIngreso cuenta = encontrado.get();
        Instant ahora = clock.instant();
        // Mientras dure el bloqueo no se verifica la contraseña: así no se puede seguir adivinando
        // While locked the password is not checked, so guessing cannot continue
        if (cuenta.bloqueadoHasta() != null && cuenta.bloqueadoHasta().isAfter(ahora)) {
            throw new CuentaBloqueadaException(Duration.between(ahora, cuenta.bloqueadoHasta()));
        }
        if (!hash.coincide(clave, cuenta.hashContrasenia())) {
            fallos.registrar(cuenta.id(), MAXIMO_FALLOS, ahora.plus(DURACION_BLOQUEO));
            throw new CredencialesInvalidasException();
        }
        if (!cuenta.activo()) {
            throw new CredencialesInvalidasException();
        }
        return cuenta.id();
    }

    @FunctionalInterface
    interface RegistroFallos {
        void registrar(UUID id, int maximoFallos, Instant bloquearHasta);
    }
}
