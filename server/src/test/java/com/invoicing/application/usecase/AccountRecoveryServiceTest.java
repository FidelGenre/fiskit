package com.invoicing.application.usecase;

import java.util.Locale;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ManageAccountUseCase.Profile;
import com.invoicing.application.port.in.InvalidTokenException;
import com.invoicing.application.usecase.TestAccounts.InMemoryOutbox;
import com.invoicing.application.usecase.TestAccounts.FakeHasher;
import com.invoicing.application.usecase.TestAccounts.MutableClock;
import com.invoicing.application.usecase.TestAccounts.InMemorySessions;
import com.invoicing.application.usecase.TestAccounts.InMemoryTokens;
import com.invoicing.application.usecase.TestAccounts.User;
import com.invoicing.application.usecase.TestAccounts.InMemoryUsers;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccountRecoveryServiceTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-08T12:00:00Z"));
    private final InMemoryUsers users = new InMemoryUsers();
    private final InMemorySessions sessions = new InMemorySessions();
    private final InMemoryTokens tokens = new InMemoryTokens();
    private final InMemoryOutbox outbox = new InMemoryOutbox();
    private AccountRecoveryService service;
    private User ana;

    @BeforeEach
    void prepare() {
        AccountNotifier notifier = new AccountNotifier(tokens, outbox,
                new EmailTemplates("Fiskit", "https://app.fiskit.test/"), clock);
        service = new AccountRecoveryService(users, sessions, tokens, new FakeHasher(), notifier, clock);
        users.registerCompany("Acme", "Ana", "ana@acme.com", "hash:old-password", Locale.ENGLISH);
        ana = users.byEmail.get("ana@acme.com");
    }

    @Test
    void verificationLinkVerifiesTheEmailOnlyOnce() {
        service.resendVerification(anaSession());
        String token = outbox.lastToken();
        assertThat(token).startsWith("vfy_");

        service.verifyEmail(token);

        assertThat(ana.verified).isTrue();
        assertThatThrownBy(() -> service.verifyEmail(token)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verifiedEmailResendsNothing() {
        ana.verified = true;
        service.resendVerification(anaSession());
        assertThat(outbox.sent).isEmpty();
    }

    @Test
    void onlyTheLatestLinkIsValid() {
        service.resendVerification(anaSession());
        String first = outbox.lastToken();
        service.resendVerification(anaSession());

        assertThatThrownBy(() -> service.verifyEmail(first)).isInstanceOf(InvalidTokenException.class);
        service.verifyEmail(outbox.lastToken());
    }

    @Test
    void expiredLinkDoesNotWork() {
        service.resendVerification(anaSession());
        clock.advance(AccountNotifier.VERIFICATION_VALIDITY.plusSeconds(1));
        assertThatThrownBy(() -> service.verifyEmail(outbox.lastToken()))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void resetChangesThePasswordClosesSessionsAndNotifies() {
        sessions.create(ana.id, new byte[] {1}, clock.instant().plusSeconds(60));
        sessions.create(ana.id, new byte[] {2}, clock.instant().plusSeconds(60));
        ana.lockedUntil = clock.instant().plusSeconds(600);

        service.requestReset("  ANA@acme.com ");
        String token = outbox.lastToken();
        assertThat(token).startsWith("rst_");
        assertThat(outbox.last().text()).contains("https://app.fiskit.test/reset-password?token=");

        service.resetPassword(token, "new-password-123");

        assertThat(ana.hash).isEqualTo("hash:new-password-123");
        assertThat(ana.lockedUntil).isNull();
        assertThat(ana.verified).isTrue();
        assertThat(sessions.valid).isEmpty();
        assertThat(outbox.last().subject()).startsWith("You changed your password");
        assertThatThrownBy(() -> service.resetPassword(token, "another-password-123"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void invalidPasswordDoesNotConsumeTheLink() {
        service.requestReset("ana@acme.com");
        String token = outbox.lastToken();

        assertThatThrownBy(() -> service.resetPassword(token, "tooShort"))
                .isInstanceOf(InvalidDataException.class);
        service.resetPassword(token, "now-it-is-long");
        assertThat(ana.hash).isEqualTo("hash:now-it-is-long");
    }

    @Test
    void resetLinkExpiresInOneHour() {
        service.requestReset("ana@acme.com");
        clock.advance(Duration.ofHours(1).plusSeconds(1));
        assertThatThrownBy(() -> service.resetPassword(outbox.lastToken(), "new-password-123"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void emailWithoutAccountOrInactiveGetsNothingAndDoesNotFail() {
        service.requestReset("nobody@acme.com");
        service.requestReset("");
        service.requestReset(null);
        ana.active = false;
        service.requestReset("ana@acme.com");
        assertThat(outbox.sent).isEmpty();
    }

    @Test
    void verificationLinkCannotResetThePassword() {
        service.resendVerification(anaSession());
        assertThatThrownBy(() -> service.resetPassword(outbox.lastToken(), "new-password-123"))
                .isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> service.verifyEmail(null)).isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> service.verifyEmail("x".repeat(500))).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void onlyTheTokenHashIsStored() {
        service.resendVerification(anaSession());
        String token = outbox.lastToken();
        assertThat(tokens.tokens.keySet())
                .containsExactly(ByteBuffer.wrap(AuthenticateApiKeyService.sha256(token)));
    }

    private DashboardSession anaSession() {
        Profile profile = ana.profile();
        return new DashboardSession(profile.tenantId(), profile.userId());
    }
}
