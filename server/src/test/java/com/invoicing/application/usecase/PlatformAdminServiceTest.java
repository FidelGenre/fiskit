package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.command.AdminSession;
import com.invoicing.application.port.in.PlatformAdminUseCase.CompanyStatus;
import com.invoicing.application.port.in.PlatformAdminUseCase.StartedAdminSession;
import com.invoicing.application.port.in.InvalidCredentialsException;
import com.invoicing.application.port.in.AccountLockedException;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.usecase.TestAccounts.InMemoryAdmins;
import com.invoicing.application.usecase.TestAccounts.FakeHasher;
import com.invoicing.application.usecase.TestAccounts.InMemoryPlatform;
import com.invoicing.application.usecase.TestAccounts.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlatformAdminServiceTest {

    private static final String PASSWORD = "the-admin-password";
    private static final Duration DURATION = Duration.ofHours(8);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-08T12:00:00Z"));
    private final InMemoryAdmins admins = new InMemoryAdmins();
    private final InMemoryPlatform platform = new InMemoryPlatform();
    private PlatformAdminService service;

    @BeforeEach
    void prepare() {
        service = new PlatformAdminService(admins, platform, new FakeHasher(), clock, DURATION);
        service.createInitialAdmin(" Admin@FisKit.test ", "Fidel", PASSWORD);
    }

    @Test
    void initialAdminIsCreatedOnceAndNeverOverwritten() {
        assertThat(admins.byEmail).containsOnlyKeys("admin@fiskit.test");
        assertThat(service.createInitialAdmin("admin@fiskit.test", "Other", "another-long-password")).isFalse();
        assertThat(admins.byEmail.get("admin@fiskit.test").hash).isEqualTo("hash:" + PASSWORD);
    }

    @Test
    void adminPasswordHasAtLeastTwelveCharacters() {
        assertThatThrownBy(() -> service.createInitialAdmin("other@fiskit.test", "Other", "once-carac"))
                .isInstanceOf(InvalidDataException.class);
        assertThatThrownBy(() -> service.createInitialAdmin("no-es-email", "Other", PASSWORD))
                .isInstanceOf(InvalidDataException.class);
    }

    @Test
    void loginOpensAnEightHourSessionAndIsAudited() {
        StartedAdminSession session = service.startSession("ADMIN@fiskit.test", PASSWORD);

        assertThat(session.token()).startsWith("adm_").hasSize(47);
        assertThat(session.expires()).isEqualTo(clock.instant().plus(DURATION));
        assertThat(service.session(session.token())).contains(new AdminSession(session.profile().id()));
        assertThat(platform.actions).extracting(InMemoryPlatform.Action::action).containsExactly("LOGIN");

        service.closeSession(session.token());
        assertThat(service.session(session.token())).isEmpty();
    }

    @Test
    void adminLoginIsAlsoLockedOnBruteForce() {
        for (int i = 0; i < LoginGuard.MAX_FAILURES; i++) {
            assertThatThrownBy(() -> service.startSession("admin@fiskit.test", "wrong-password"))
                    .isInstanceOf(InvalidCredentialsException.class);
        }
        assertThatThrownBy(() -> service.startSession("admin@fiskit.test", PASSWORD))
                .isInstanceOf(AccountLockedException.class);
        assertThatThrownBy(() -> service.startSession("nobody@fiskit.test", PASSWORD))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void malformedSessionTokenIsNotLookedUp() {
        assertThat(service.session(null)).isEmpty();
        assertThat(service.session("")).isEmpty();
        assertThat(service.session("x".repeat(500))).isEmpty();
    }

    @Test
    void suspendingRequiresAReasonAndAuditsTheAction() {
        AdminSession admin = new AdminSession(admins.byEmail.get("admin@fiskit.test").id);
        UUID company = platform.addCompany();

        assertThatThrownBy(() -> service.suspend(admin, company, " "))
                .isInstanceOf(InvalidDataException.class);
        assertThat(service.suspend(admin, company, "Uso indebido").status()).isEqualTo(CompanyStatus.SUSPENDED);
        // Repeating changes nothing and does not clutter the audit log
        service.suspend(admin, company, "Again");

        assertThat(platform.actions).singleElement().satisfies(a -> {
            assertThat(a.action()).isEqualTo("SUSPEND_COMPANY");
            assertThat(a.company()).isEqualTo(company);
            assertThat(a.detail()).isEqualTo("Uso indebido");
        });

        assertThat(service.reactivate(admin, company).status()).isEqualTo(CompanyStatus.ACTIVE);
        assertThat(platform.actions).extracting(InMemoryPlatform.Action::action)
                .containsExactly("SUSPEND_COMPANY", "REACTIVATE_COMPANY");
    }

    @Test
    void missingCompanyReturns404() {
        AdminSession admin = new AdminSession(UUID.randomUUID());
        assertThatThrownBy(() -> service.reactivate(admin, UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void monthCountsFromTheFirstInArgentinaTime() {
        service.summary();
        // November 1, 00:00 in Argentina (UTC-3) = 03:00 UTC
        assertThat(platform.lastFrom).isEqualTo(Instant.parse("2026-11-01T03:00:00Z"));
        service.companies("  acme  ");
        assertThat(platform.lastSearch).isEqualTo("acme");
    }
}
