package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.out.SessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthenticateDashboardServiceTest {

    private static final String TOKEN = "t".repeat(40);
    private static final String VALID_SESSION = "ses_valid";
    private static final DashboardSession SESSION = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());

    /** Only recognizes the hash of VALID_SESSION: proves the lookup is by hash and not by the plaintext token. */
    private final SessionRepository sessions = new SessionRepository() {
        @Override
        public void create(UUID userId, byte[] hashToken, Instant expires) {
        }

        @Override
        public Optional<DashboardSession> findValid(byte[] hashToken, Instant now) {
            return Arrays.equals(hashToken, AuthenticateApiKeyService.sha256(VALID_SESSION))
                    ? Optional.of(SESSION)
                    : Optional.empty();
        }

        @Override
        public void revoke(byte[] hashToken) {
        }

        @Override
        public void revokeAll(UUID userId) {
        }
    };

    private final AuthenticateDashboardService service = new AuthenticateDashboardService(sessions, Clock.systemUTC(), TOKEN);

    @Test
    void validatesTheInternalToken() {
        assertThat(service.isInternalTokenValid(TOKEN)).isTrue();
        assertThat(service.isInternalTokenValid("t".repeat(39) + "x")).isFalse();
        assertThat(service.isInternalTokenValid(null)).isFalse();
    }

    @Test
    void resolvesTheSessionByTokenHash() {
        assertThat(service.session(VALID_SESSION)).contains(SESSION);
        assertThat(service.session("ses_other")).isEmpty();
        assertThat(service.session(null)).isEmpty();
        assertThat(service.session("")).isEmpty();
        assertThat(service.session("x".repeat(500))).isEmpty();
    }

    @Test
    void doesNotStartWithAShortToken() {
        assertThatThrownBy(() -> new AuthenticateDashboardService(sessions, Clock.systemUTC(), "corto"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
