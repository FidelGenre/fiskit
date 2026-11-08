package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.AccountRecoveryUseCase;
import com.invoicing.application.port.in.InvalidTokenException;
import com.invoicing.application.port.out.PasswordHasherPort;
import com.invoicing.application.port.out.SessionRepository;
import com.invoicing.application.port.out.EmailTokenRepository;
import com.invoicing.application.port.out.EmailTokenRepository.Purpose;
import com.invoicing.application.port.out.UserRepository;
import java.time.Clock;
import java.util.UUID;

/**
 * Verificación del email y recuperación de la contraseña.
 *
 * <p>Email verification and password reset.
 */
public class AccountRecoveryService implements AccountRecoveryUseCase {

    /** Los tokens que emitimos miden 47 caracteres; algo mucho más largo no puede ser válido. */
    private static final int MAX_TOKEN_LENGTH = 128;

    private final UserRepository users;
    private final SessionRepository sessions;
    private final EmailTokenRepository tokens;
    private final PasswordHasherPort hash;
    private final AccountNotifier notifier;
    private final Clock clock;

    public AccountRecoveryService(UserRepository users, SessionRepository sessions, EmailTokenRepository tokens,
            PasswordHasherPort hash, AccountNotifier notifier, Clock clock) {
        this.users = users;
        this.sessions = sessions;
        this.tokens = tokens;
        this.hash = hash;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Override
    public void verifyEmail(String token) {
        UUID userId = consume(Purpose.VERIFY_EMAIL, token);
        users.markEmailVerified(userId);
    }

    @Override
    public void resendVerification(DashboardSession session) {
        users.profile(session.userId())
                .filter(profile -> !profile.emailVerified())
                .ifPresent(notifier::sendVerification);
    }

    @Override
    public void requestReset(String email) {
        String normalized = ManageAccountService.normalize(email);
        if (normalized.isEmpty() || normalized.length() > 254) {
            return;
        }
        users.activeProfileByEmail(normalized).ifPresent(notifier::sendReset);
    }

    @Override
    public void resetPassword(String token, String newPassword) {
        // Primero la contraseña: si no es válida, el enlace sigue sirviendo para otro intento
        // Password first: if invalid, the link remains usable for another try
        ManageAccountService.validatePassword(newPassword);
        UUID userId = consume(Purpose.RESET_PASSWORD, token);
        users.changePassword(userId, hash.hash(newPassword));
        // Quien tenía la contraseña vieja (o una sesión robada) queda afuera
        // Whoever had the old password (or a stolen session) is logged out
        sessions.revokeAll(userId);
        // Recibir el enlace prueba que el email es de la persona
        // Receiving the link proves the email belongs to the person
        users.markEmailVerified(userId);
        users.profile(userId).ifPresent(notifier::notifyPasswordChanged);
    }

    private UUID consume(Purpose purpose, String token) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            throw new InvalidTokenException();
        }
        return tokens.consume(purpose, AuthenticateApiKeyService.sha256(token.strip()), clock.instant())
                .orElseThrow(InvalidTokenException::new);
    }
}
