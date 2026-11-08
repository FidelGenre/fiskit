package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.AuthenticateDashboardUseCase;
import com.invoicing.application.port.out.SessionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Optional;

public class AuthenticateDashboardService implements AuthenticateDashboardUseCase {

    private static final int MIN_TOKEN_LENGTH = 32;
    /** Los tokens que emitimos miden 47 caracteres; algo mucho más largo no puede ser válido. */
    private static final int MAX_SESSION_LENGTH = 128;

    private final SessionRepository sessions;
    private final Clock clock;
    private final byte[] tokenExpected;

    public AuthenticateDashboardService(SessionRepository sessions, Clock clock, String tokenExpected) {
        if (tokenExpected == null || tokenExpected.length() < MIN_TOKEN_LENGTH) {
            throw new IllegalArgumentException("El token interno debe tener al menos 32 caracteres");
        }
        this.sessions = sessions;
        this.clock = clock;
        this.tokenExpected = tokenExpected.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public boolean isInternalTokenValid(String internalToken) {
        // Comparación en tiempo constante: no revela cuántos caracteres coinciden
        // Constant-time comparison: does not reveal how many characters match
        return internalToken != null
                && MessageDigest.isEqual(tokenExpected, internalToken.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Optional<DashboardSession> session(String sessionToken) {
        if (sessionToken == null || sessionToken.isEmpty() || sessionToken.length() > MAX_SESSION_LENGTH) {
            return Optional.empty();
        }
        // Se busca por hash: el token en claro nunca toca la base
        return sessions.findValid(AuthenticateApiKeyService.sha256(sessionToken), clock.instant());
    }
}
