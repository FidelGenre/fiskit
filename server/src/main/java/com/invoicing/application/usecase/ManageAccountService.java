package com.invoicing.application.usecase;

import com.invoicing.domain.message.Messages;
import com.invoicing.domain.message.Message;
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

/** Dashboard accounts: company sign-up, login with brute-force lockout, and opaque sessions. */
public class ManageAccountService implements ManageAccountUseCase {

    static final int MAX_FAILURES = LoginGuard.MAX_FAILURES;
    static final Duration LOCK_DURATION = LoginGuard.LOCK_DURATION;

    static final int MIN_PASSWORD = 10;
    /** Argon2 accepts any length, but a limit keeps the hash from becoming a DoS vector. */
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
        String company = text(command.company(), "company_name", "account.field.companyName", 2, 200);
        String name = text(command.name(), "name", "account.field.name", 1, 100);
        String email = isValidEmail(command.email());
        validatePassword(command.password());
        Profile profile = users.registerCompany(company, name, email, hash.hash(command.password()),
                Messages.supported(command.locale()));
        // The verification email is queued; it is retried if the provider fails
        notifier.sendVerification(profile);
        return openSession(profile);
    }

    @Override
    public StartedSession startSession(String email, String password, Locale locale) {
        String normalized = normalize(email);
        boolean tooLong = password != null && password.length() > MAX_PASSWORD;
        Optional<LoginUser> found = normalized.isEmpty() || tooLong
                ? Optional.empty()
                : users.findForLogin(normalized);
        UUID userId = control.verify(found, tooLong ? "" : password, users::registerFailure);

        users.registerLogin(userId, Messages.supported(locale));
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
                .orElseThrow(() -> new ResourceNotFoundException(Message.of("account.session.userMissing")));
    }

    @Override
    public Profile updateProfile(DashboardSession session, String name, String company) {
        users.updateNames(session.userId(), session.tenantId(), required("name", name, 120),
                required("company", company, 200));
        return profile(session);
    }

    @Override
    public void changePassword(DashboardSession session, String currentPassword, String newPassword) {
        Profile profile = profile(session);
        LoginUser user = users.findForLogin(profile.email())
                .orElseThrow(InvalidCredentialsException::new);
        if (currentPassword == null || currentPassword.length() > MAX_PASSWORD
                || !hash.matches(currentPassword, user.passwordHash())) {
            throw new InvalidCredentialsException();
        }
        validatePassword(newPassword);
        users.changePassword(session.userId(), hash.hash(newPassword));
        sessions.revokeAll(session.userId());
    }

    private static String required(String field, String value, int max) {
        String clean = value == null ? "" : value.strip();
        if (clean.isEmpty()) {
            throw new InvalidDataException(field, Message.of("field.required", field));
        }
        if (clean.length() > max) {
            throw new InvalidDataException(field, Message.of("field.maxLength", max));
        }
        return clean;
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

    /** Password rules, shared with password reset and admins. */
    static void validatePassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD) {
            throw new InvalidDataException("password",
                    Message.of("password.tooShort", MIN_PASSWORD));
        }
        if (password.length() > MAX_PASSWORD) {
            throw new InvalidDataException("password",
                    Message.of("password.tooLong", MAX_PASSWORD));
        }
    }

    static String text(String value, String field, String description, int minimum, int maximum) {
        String clean = value == null ? "" : value.strip();
        if (clean.length() < minimum) {
            throw new InvalidDataException(field, Message.of("field.fillIn", Message.of(description)));
        }
        if (clean.length() > maximum) {
            throw new InvalidDataException(field, Message.of("field.maxLength", maximum));
        }
        return clean;
    }

    static String isValidEmail(String value) {
        String email = normalize(value);
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw new InvalidDataException("email", Message.of("email.invalid"));
        }
        return email;
    }

    static String normalize(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
}
