package com.invoicing.application.usecase;

import java.util.Locale;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.InvalidCredentialsException;
import com.invoicing.application.port.in.AccountLockedException;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.EmailNotVerifiedException;
import com.invoicing.application.usecase.TestAccounts.InMemoryOutbox;
import com.invoicing.application.usecase.TestAccounts.FakeHasher;
import com.invoicing.application.usecase.TestAccounts.MutableClock;
import com.invoicing.application.usecase.TestAccounts.InMemorySessions;
import com.invoicing.application.usecase.TestAccounts.InMemoryTokens;
import com.invoicing.application.usecase.TestAccounts.InMemoryUsers;
import com.invoicing.application.port.in.ManageAccountUseCase.Profile;
import com.invoicing.application.port.in.ManageAccountUseCase.RegisterAccountCommand;
import com.invoicing.application.port.in.ManageAccountUseCase.StartedSession;
import com.invoicing.application.port.out.EmailAlreadyRegisteredException;
import com.invoicing.application.port.out.PasswordHasherPort;
import com.invoicing.application.port.out.SessionRepository;
import com.invoicing.application.port.out.UserRepository;
import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ManageAccountServiceTest {

    private static final String PASSWORD = "a-long-password";
    private static final Duration SESSION_DURATION = Duration.ofDays(7);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-08T12:00:00Z"));
    private final FakeHasher hash = new FakeHasher();
    private final InMemoryUsers users = new InMemoryUsers();
    private final InMemorySessions sessions = new InMemorySessions();
    private final InMemoryOutbox outbox = new InMemoryOutbox();
    private ManageAccountService service;

    @BeforeEach
    void prepare() {
        AccountNotifier notifier = new AccountNotifier(new InMemoryTokens(), outbox,
                new EmailTemplates("FisKit", "https://app.fiskit.test"), clock);
        service = new ManageAccountService(users, sessions, hash, notifier, clock, SESSION_DURATION);
    }

    @Test
    void registersTheCompanyAndOpensASession() {
        StartedSession session = service.register(
                new RegisterAccountCommand("  Acme S.A. ", "Ana", "  Ana@Acme.COM ", PASSWORD, Locale.ENGLISH));

        assertThat(session.profile().company()).isEqualTo("Acme S.A.");
        assertThat(session.profile().email()).isEqualTo("ana@acme.com");
        assertThat(session.token()).startsWith("ses_").hasSize(47);
        assertThat(session.expires()).isEqualTo(clock.instant().plus(SESSION_DURATION));
        // The token hash is stored, never the token
        assertThat(sessions.valid.keySet()).containsExactly(ByteBuffer.wrap(AuthenticateApiKeyService.sha256(session.token())));
        // And the password, only hashed
        assertThat(users.byEmail.get("ana@acme.com").hash).isEqualTo("hash:" + PASSWORD);
        // Starts unverified, with the verification email in the queue
        assertThat(session.profile().emailVerified()).isFalse();
        assertThat(outbox.sent).singleElement()
                .satisfies(email -> {
                    assertThat(email.recipient()).isEqualTo("ana@acme.com");
                    assertThat(email.text()).contains("https://app.fiskit.test/verify-email?token=vfy_");
                });
    }

    @Test
    void emailsUseTheBrowserLanguageOfTheSignupAndThenOfTheLastLogin() {
        StartedSession session = service.register(
                new RegisterAccountCommand("Acme", "Ana", "ana@acme.com", PASSWORD, Locale.forLanguageTag("es-AR")));

        assertThat(session.profile().locale()).isEqualTo(Locale.forLanguageTag("es"));
        assertThat(outbox.sent.getLast().subject()).isEqualTo("Confirmá tu email en FisKit");

        service.startSession("ana@acme.com", PASSWORD, Locale.FRENCH);
        assertThat(users.byEmail.get("ana@acme.com").profile().locale()).isEqualTo(Locale.ENGLISH);
    }

    @Test
    void requireVerifiedEmailRejectsUntilVerified() {
        StartedSession session = registerAna();
        DashboardSession dashboard = new DashboardSession(session.profile().tenantId(), session.profile().userId());

        assertThatThrownBy(() -> service.requireEmailVerified(dashboard)).isInstanceOf(EmailNotVerifiedException.class);
        users.markEmailVerified(session.profile().userId());
        service.requireEmailVerified(dashboard);
    }

    @Test
    void validatesSignupData() {
        assertInvalidField(new RegisterAccountCommand(" ", "Ana", "ana@acme.com", PASSWORD, Locale.ENGLISH), "company_name");
        assertInvalidField(new RegisterAccountCommand("Acme", "", "ana@acme.com", PASSWORD, Locale.ENGLISH), "name");
        assertInvalidField(new RegisterAccountCommand("Acme", "Ana", "ana@", PASSWORD, Locale.ENGLISH), "email");
        assertInvalidField(new RegisterAccountCommand("Acme", "Ana", "ana@acme.com", "tooShort", Locale.ENGLISH), "password");
        assertInvalidField(new RegisterAccountCommand("Acme", "Ana", "ana@acme.com", "x".repeat(129), Locale.ENGLISH), "password");
        assertInvalidField(new RegisterAccountCommand("A".repeat(201), "Ana", "ana@acme.com", PASSWORD, Locale.ENGLISH), "company_name");
        assertThat(users.byEmail).isEmpty();
    }

    @Test
    void duplicateEmailDoesNotCreateAnotherAccount() {
        registerAna();
        assertThatThrownBy(() -> service.register(
                new RegisterAccountCommand("Other", "Ana", "ANA@acme.com", PASSWORD, Locale.ENGLISH)))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void logsInWithCaseInsensitiveEmail() {
        registerAna();

        StartedSession session = service.startSession(" ANA@acme.com", PASSWORD, Locale.ENGLISH);

        assertThat(session.profile().name()).isEqualTo("Ana");
        assertThat(sessions.valid).hasSize(2);
    }

    @Test
    void wrongPasswordDoesNotRevealWhetherTheEmailExists() {
        registerAna();

        assertThatThrownBy(() -> service.startSession("ana@acme.com", "another-password", Locale.ENGLISH))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Incorrect email or password");
        int verificationsBefore = hash.verifications;
        assertThatThrownBy(() -> service.startSession("nobody@acme.com", PASSWORD, Locale.ENGLISH))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Incorrect email or password");
        // A hash is checked even for an unknown email, so it takes the same time
        assertThat(hash.verifications).isEqualTo(verificationsBefore + 1);
    }

    @Test
    void locksTheAccountAfterFiveConsecutiveFailuresAndUnlocksItLater() {
        registerAna();
        for (int i = 0; i < ManageAccountService.MAX_FAILURES; i++) {
            assertThatThrownBy(() -> service.startSession("ana@acme.com", "mal-mal-mal", Locale.ENGLISH))
                    .isInstanceOf(InvalidCredentialsException.class);
        }

        // Locked: not even the right password gets in
        assertThatThrownBy(() -> service.startSession("ana@acme.com", PASSWORD, Locale.ENGLISH))
                .isInstanceOf(AccountLockedException.class)
                .satisfies(e -> assertThat(((AccountLockedException) e).remaining())
                        .isEqualTo(ManageAccountService.LOCK_DURATION));

        clock.advance(ManageAccountService.LOCK_DURATION.plusSeconds(1));
        assertThat(service.startSession("ana@acme.com", PASSWORD, Locale.ENGLISH).profile().email()).isEqualTo("ana@acme.com");
        assertThat(users.byEmail.get("ana@acme.com").failures).isZero();
    }

    @Test
    void successfulLoginResetsFailures() {
        registerAna();
        assertThatThrownBy(() -> service.startSession("ana@acme.com", "mal-mal-mal", Locale.ENGLISH))
                .isInstanceOf(InvalidCredentialsException.class);
        service.startSession("ana@acme.com", PASSWORD, Locale.ENGLISH);
        assertThat(users.byEmail.get("ana@acme.com").failures).isZero();
    }

    @Test
    void inactiveUserCannotLogIn() {
        registerAna();
        users.byEmail.get("ana@acme.com").active = false;
        assertThatThrownBy(() -> service.startSession("ana@acme.com", PASSWORD, Locale.ENGLISH))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void logoutRevokesTheToken() {
        StartedSession session = registerAna();

        service.closeSession(session.token());
        service.closeSession(null);

        assertThat(sessions.valid).isEmpty();
    }

    @Test
    void thePersonChangesTheirNameAndTheCompanyName() {
        StartedSession session = registerAna();
        DashboardSession dashboard = new DashboardSession(session.profile().tenantId(), session.profile().userId());

        var updated = service.updateProfile(dashboard, "  Ana López ", "Acme SRL");

        assertThat(updated.name()).isEqualTo("Ana López");
        assertThat(updated.company()).isEqualTo("Acme SRL");
        assertThatThrownBy(() -> service.updateProfile(dashboard, " ", "Acme"))
                .isInstanceOf(InvalidDataException.class);
    }

    @Test
    void changingThePasswordNeedsTheCurrentOneAndClosesEverySession() {
        StartedSession session = registerAna();
        DashboardSession dashboard = new DashboardSession(session.profile().tenantId(), session.profile().userId());

        assertThatThrownBy(() -> service.changePassword(dashboard, "wrong-password", "another-long-password"))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> service.changePassword(dashboard, PASSWORD, "short"))
                .isInstanceOf(InvalidDataException.class);

        service.changePassword(dashboard, PASSWORD, "another-long-password");

        assertThat(sessions.valid).isEmpty();
        assertThat(service.startSession("ana@acme.com", "another-long-password", Locale.ENGLISH)).isNotNull();
        assertThatThrownBy(() -> service.startSession("ana@acme.com", PASSWORD, Locale.ENGLISH))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    private StartedSession registerAna() {
        return service.register(new RegisterAccountCommand("Acme S.A.", "Ana", "ana@acme.com", PASSWORD, Locale.ENGLISH));
    }

    private void assertInvalidField(RegisterAccountCommand command, String field) {
        assertThatThrownBy(() -> service.register(command))
                .isInstanceOf(InvalidDataException.class)
                .satisfies(e -> assertThat(((InvalidDataException) e).field()).isEqualTo(field));
    }
}
