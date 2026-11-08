package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.InvalidCredentialsException;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.EmailNotVerifiedException;
import com.invoicing.application.port.in.ManageAccountUseCase;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.port.out.PasswordHasherPort;
import com.invoicing.application.port.out.SessionRepository;
import com.invoicing.application.port.out.UserRepository;
import com.invoicing.application.port.out.UserRepository.LoginUser;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Cuentas del dashboard: alta de empresa, login con bloqueo por fuerza bruta y sesiones opacas.
 *
 * <p>Dashboard accounts: company sign-up, login with brute-force lockout, and opaque sessions.
 */
public class ManageAccountService implements ManageAccountUseCase {

    static final int MAX_FAILURES = LoginGuard.MAX_FAILURES;
    static final Duration LOCK_DURATION = LoginGuard.LOCK_DURATION;

    static final int MIN_PASSWORD = 10;
    /** Argon2 acepta cualquier largo, pero un límite evita usar el hash como vector de DoS. */
    static final int MAX_PASSWORD = 128;

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String TOKEN_PREFIX = "ses_";

    private final UserRepository users;
    private final SessionRepository sessions;
    private final PasswordHasherPort hash;
    private final AccountNotifier notifier;
    private final Clock clock;
    private final Duration sessionDuration;
    private final LoginGuard control;

    public ManageAccountService(UserRepository users, SessionRepository sessions, PasswordHasherPort hash,
            AccountNotifier notifier, Clock clock, Duration sessionDuration) {
        this.users = users;
        this.sessions = sessions;
        this.hash = hash;
        this.notifier = notifier;
        this.clock = clock;
        this.sessionDuration = sessionDuration;
        this.control = new LoginGuard(hash, clock);
    }

    @Override
    public StartedSession register(RegisterAccountCommand command) {
        String company = text(command.company(), "company_name", "el nombre de la empresa", 2, 200);
        String name = text(command.name(), "name", "tu nombre", 1, 100);
        String email = isValidEmail(command.email());
        validatePassword(command.password());
        Profile profile = users.registerCompany(company, name, email, hash.hash(command.password()));
        // El email de verificación queda en la cola; si el proveedor falla, se reintenta solo
        // The verification email is queued; it is retried if the provider fails
        notifier.sendVerification(profile);
        return openSession(profile);
    }

    @Override
    public StartedSession startSession(String email, String password) {
        String normalized = normalize(email);
        boolean tooLong = password != null && password.length() > MAX_PASSWORD;
        Optional<LoginUser> found = normalized.isEmpty() || tooLong
                ? Optional.empty()
                : users.findForLogin(normalized);
        UUID userId = control.verify(found, tooLong ? "" : password, users::registerFailure);

        users.registerLogin(userId);
        Profile profile = users.profile(userId).orElseThrow(InvalidCredentialsException::new);
        return openSession(profile);
    }

    @Override
    public void closeSession(String sessionToken) {
        if (sessionToken != null && !sessionToken.isEmpty()) {
            sessions.revoke(AuthenticateApiKeyService.sha256(sessionToken));
        }
    }

    @Override
    public Profile profile(DashboardSession session) {
        return users.profile(session.userId())
                .orElseThrow(() -> new ResourceNotFoundException("No existe el usuario de la sesión"));
    }

    @Override
    public void requireEmailVerified(DashboardSession session) {
        if (!profile(session).emailVerified()) {
            throw new EmailNotVerifiedException();
        }
    }

    private StartedSession openSession(Profile profile) {
        String token = RandomTokens.next(TOKEN_PREFIX);
        Instant expires = clock.instant().plus(sessionDuration);
        sessions.create(profile.userId(), AuthenticateApiKeyService.sha256(token), expires);
        return new StartedSession(token, expires, profile);
    }

    /** Reglas de contraseña, compartidas con el restablecimiento y el admin. */
    static void validatePassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD) {
            throw new InvalidDataException("password",
                    "La contraseña debe tener al menos " + MIN_PASSWORD + " caracteres");
        }
        if (password.length() > MAX_PASSWORD) {
            throw new InvalidDataException("password",
                    "La contraseña admite hasta " + MAX_PASSWORD + " caracteres");
        }
    }

    static String text(String value, String field, String description, int minimum, int maximum) {
        String clean = value == null ? "" : value.strip();
        if (clean.length() < minimum) {
            throw new InvalidDataException(field, "Completá " + description);
        }
        if (clean.length() > maximum) {
            throw new InvalidDataException(field, "El campo admite hasta " + maximum + " caracteres");
        }
        return clean;
    }

    static String isValidEmail(String value) {
        String email = normalize(value);
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw new InvalidDataException("email", "El email no es válido");
        }
        return email;
    }

    static String normalize(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
}
