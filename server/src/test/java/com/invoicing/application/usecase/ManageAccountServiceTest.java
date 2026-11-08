package com.invoicing.application.usecase;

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

    private static final String PASSWORD = "una-contraseña-larga";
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
                new EmailTemplates("Fiskit", "https://app.fiskit.test"), clock);
        service = new ManageAccountService(users, sessions, hash, notifier, clock, SESSION_DURATION);
    }

    @Test
    void registersTheCompanyAndOpensASession() {
        StartedSession session = service.register(
                new RegisterAccountCommand("  Acme S.A. ", "Ana", "  Ana@Acme.COM ", PASSWORD));

        assertThat(session.profile().company()).isEqualTo("Acme S.A.");
        assertThat(session.profile().email()).isEqualTo("ana@acme.com");
        assertThat(session.token()).startsWith("ses_").hasSize(47);
        assertThat(session.expires()).isEqualTo(clock.instant().plus(SESSION_DURATION));
        // Se guarda el hash del token, nunca el token
        assertThat(sessions.valid.keySet()).containsExactly(ByteBuffer.wrap(AuthenticateApiKeyService.sha256(session.token())));
        // Y la contraseña, solo hasheada
        assertThat(users.byEmail.get("ana@acme.com").hash).isEqualTo("hash:" + PASSWORD);
        // Arranca sin verificar y con el email de verificación en la cola
        assertThat(session.profile().emailVerified()).isFalse();
        assertThat(outbox.sent).singleElement()
                .satisfies(email -> {
                    assertThat(email.recipient()).isEqualTo("ana@acme.com");
                    assertThat(email.text()).contains("https://app.fiskit.test/verify-email?token=vfy_");
                });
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
        assertInvalidField(new RegisterAccountCommand(" ", "Ana", "ana@acme.com", PASSWORD), "company_name");
        assertInvalidField(new RegisterAccountCommand("Acme", "", "ana@acme.com", PASSWORD), "name");
        assertInvalidField(new RegisterAccountCommand("Acme", "Ana", "ana@", PASSWORD), "email");
        assertInvalidField(new RegisterAccountCommand("Acme", "Ana", "ana@acme.com", "tooShort"), "password");
        assertInvalidField(new RegisterAccountCommand("Acme", "Ana", "ana@acme.com", "x".repeat(129)), "password");
        assertInvalidField(new RegisterAccountCommand("A".repeat(201), "Ana", "ana@acme.com", PASSWORD), "company_name");
        assertThat(users.byEmail).isEmpty();
    }

    @Test
    void duplicateEmailDoesNotCreateAnotherAccount() {
        registerAna();
        assertThatThrownBy(() -> service.register(
                new RegisterAccountCommand("Otra", "Ana", "ANA@acme.com", PASSWORD)))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void logsInWithCaseInsensitiveEmail() {
        registerAna();

        StartedSession session = service.startSession(" ANA@acme.com", PASSWORD);

        assertThat(session.profile().name()).isEqualTo("Ana");
        assertThat(sessions.valid).hasSize(2);
    }

    @Test
    void wrongPasswordDoesNotRevealWhetherTheEmailExists() {
        registerAna();

        assertThatThrownBy(() -> service.startSession("ana@acme.com", "otra-contraseña"))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email o contraseña incorrectos");
        int verificationsBefore = hash.verifications;
        assertThatThrownBy(() -> service.startSession("nadie@acme.com", PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email o contraseña incorrectos");
        // También con un email inexistente se verifica un hash, para que tarde lo mismo
        assertThat(hash.verifications).isEqualTo(verificationsBefore + 1);
    }

    @Test
    void locksTheAccountAfterFiveConsecutiveFailuresAndUnlocksItLater() {
        registerAna();
        for (int i = 0; i < ManageAccountService.MAX_FAILURES; i++) {
            assertThatThrownBy(() -> service.startSession("ana@acme.com", "mal-mal-mal"))
                    .isInstanceOf(InvalidCredentialsException.class);
        }

        // Bloqueada: ni siquiera la contraseña correcta entra
        assertThatThrownBy(() -> service.startSession("ana@acme.com", PASSWORD))
                .isInstanceOf(AccountLockedException.class)
                .satisfies(e -> assertThat(((AccountLockedException) e).remaining())
                        .isEqualTo(ManageAccountService.LOCK_DURATION));

        clock.advance(ManageAccountService.LOCK_DURATION.plusSeconds(1));
        assertThat(service.startSession("ana@acme.com", PASSWORD).profile().email()).isEqualTo("ana@acme.com");
        assertThat(users.byEmail.get("ana@acme.com").failures).isZero();
    }

    @Test
    void successfulLoginResetsFailures() {
        registerAna();
        assertThatThrownBy(() -> service.startSession("ana@acme.com", "mal-mal-mal"))
                .isInstanceOf(InvalidCredentialsException.class);
        service.startSession("ana@acme.com", PASSWORD);
        assertThat(users.byEmail.get("ana@acme.com").failures).isZero();
    }

    @Test
    void inactiveUserCannotLogIn() {
        registerAna();
        users.byEmail.get("ana@acme.com").active = false;
        assertThatThrownBy(() -> service.startSession("ana@acme.com", PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void logoutRevokesTheToken() {
        StartedSession session = registerAna();

        service.closeSession(session.token());
        service.closeSession(null);

        assertThat(sessions.valid).isEmpty();
    }

    private StartedSession registerAna() {
        return service.register(new RegisterAccountCommand("Acme S.A.", "Ana", "ana@acme.com", PASSWORD));
    }

    private void assertInvalidField(RegisterAccountCommand command, String field) {
        assertThatThrownBy(() -> service.register(command))
                .isInstanceOf(InvalidDataException.class)
                .satisfies(e -> assertThat(((InvalidDataException) e).field()).isEqualTo(field));
    }
}
