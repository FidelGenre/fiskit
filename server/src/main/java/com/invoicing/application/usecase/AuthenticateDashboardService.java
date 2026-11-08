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
    /** The tokens we issue are 47 characters long; anything much longer cannot be valid. */
    private static final int MAX_SESSION_LENGTH = 128;

    private final SessionRepository sessions;
    private final Clock clock;
    private final byte[] tokenExpected;

    public AuthenticateDashboardService(SessionRepository sessions, Clock clock, String tokenExpected) {
        if (tokenExpected == null || tokenExpected.length() < MIN_TOKEN_LENGTH) {
            throw new IllegalArgumentException("The internal token must have at least 32 characters");
        }
        this.sessions = sessions;
        this.clock = clock;
        this.tokenExpected = tokenExpected.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public boolean isInternalTokenValid(String internalToken) {
        // Constant-time comparison: does not reveal how many characters match
        return internalToken != null
                && MessageDigest.isEqual(tokenExpected, internalToken.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Optional<DashboardSession> session(String sessionToken) {
        if (sessionToken == null || sessionToken.isEmpty() || sessionToken.length() > MAX_SESSION_LENGTH) {
            return Optional.empty();
        }
        // Looked up by hash: the plaintext token never touches the database
        return sessions.findValid(AuthenticateApiKeyService.sha256(sessionToken), clock.instant());
    }
}
