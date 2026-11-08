package com.invoicing.application.usecase;

import com.invoicing.application.port.in.InvalidCredentialsException;
import com.invoicing.application.port.in.AccountLockedException;
import com.invoicing.application.port.out.PasswordHasherPort;
import com.invoicing.application.port.out.UserRepository.LoginUser;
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
final class LoginGuard {

    /** Intentos fallidos seguidos antes de bloquear. / Failed attempts in a row before locking. */
    static final int MAX_FAILURES = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final PasswordHasherPort hash;
    private final Clock clock;
    /**
     * Hash de una contraseña que nadie conoce. Si el email no existe se verifica contra este, así la
     * respuesta tarda lo mismo y no revela qué emails tienen cuenta.
     *
     * <p>Hash of a password nobody knows. Unknown emails are checked against it so the response time
     * does not reveal which emails are registered.
     */
    private final String hashFake;

    LoginGuard(PasswordHasherPort hash, Clock clock) {
        this.hash = hash;
        this.clock = clock;
        this.hashFake = hash.hash(RandomTokens.next(""));
    }

    /**
     * @param encontrado la cuenta del email, si existe
     * @param fallos guarda un intento fallido (y bloquea al llegar al máximo)
     * @return el id de la cuenta si la contraseña es correcta y la cuenta está activa
     * @throws CredencialesInvalidasException si no coincide o la cuenta está inactiva (no dice cuál)
     * @throws CuentaBloqueadaException mientras dure el bloqueo
     */
    UUID verify(Optional<LoginUser> found, String password, FailureRecord failures) {
        String key = password == null ? "" : password;
        if (found.isEmpty()) {
            hash.matches(key, hashFake);
            throw new InvalidCredentialsException();
        }
        LoginUser account = found.get();
        Instant now = clock.instant();
        // Mientras dure el bloqueo no se verifica la contraseña: así no se puede seguir adivinando
        // While locked the password is not checked, so guessing cannot continue
        if (account.lockedUntil() != null && account.lockedUntil().isAfter(now)) {
            throw new AccountLockedException(Duration.between(now, account.lockedUntil()));
        }
        if (!hash.matches(key, account.passwordHash())) {
            failures.register(account.id(), MAX_FAILURES, now.plus(LOCK_DURATION));
            throw new InvalidCredentialsException();
        }
        if (!account.active()) {
            throw new InvalidCredentialsException();
        }
        return account.id();
    }

    @FunctionalInterface
    interface FailureRecord {
        void register(UUID id, int maxFailures, Instant lockUntil);
    }
}
