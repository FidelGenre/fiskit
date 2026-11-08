package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.RateLimitUseCase.Usage;
import com.invoicing.application.port.in.RateLimitExceededException;
import com.invoicing.application.port.out.UsageCounterPort;
import com.invoicing.application.usecase.RateLimitService.Limits;
import com.invoicing.application.usecase.RateLimitService.Rule;
import com.invoicing.domain.certificate.Environment;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RateLimitServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-08T12:00:20Z");
    private static final TenantContext LIVE = new TenantContext(UUID.randomUUID(), Environment.LIVE);
    private static final TenantContext TEST = new TenantContext(LIVE.tenantId(), Environment.TEST);

    private final InMemoryCounter counter = new InMemoryCounter();
    private Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private RateLimitService service() {
        return new RateLimitService(counter, clock, new Limits(
                new Rule(3, Duration.ofMinutes(1)), new Rule(2, Duration.ofMinutes(1)),
                new Rule(2, Duration.ofMinutes(15)), new Rule(1, Duration.ofHours(1)), new Rule(1, Duration.ofHours(1))));
    }

    @Test
    void allowsUpToTheMaximumThenRejectsSayingWhenToRetry() {
        RateLimitService service = service();

        assertThat(service.api(LIVE)).isEqualTo(new Usage(true, 3, 2, Duration.ofSeconds(40)));
        service.api(LIVE);
        assertThat(service.api(LIVE).remaining()).isZero();
        Usage excedido = service.api(LIVE);

        assertThat(excedido.allowed()).isFalse();
        assertThat(excedido.remaining()).isZero();
        assertThat(excedido.restart()).isEqualTo(Duration.ofSeconds(40));
        assertThatThrownBy(excedido::require).isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("40 segundos");
    }

    @Test
    void eachEnvironmentAndCompanyHasItsOwnCounter() {
        RateLimitService service = service();
        service.api(TEST);
        service.api(TEST);

        assertThat(service.api(TEST).allowed()).isFalse();
        assertThat(service.api(LIVE).allowed()).isTrue();
        assertThat(service.api(new TenantContext(UUID.randomUUID(), Environment.TEST)).allowed()).isTrue();
    }

    @Test
    void nextWindowStartsFromZero() {
        service().api(TEST);
        service().api(TEST);
        assertThat(service().api(TEST).allowed()).isFalse();

        clock = Clock.fixed(NOW.plusSeconds(40), ZoneOffset.UTC);
        assertThat(service().api(TEST).allowed()).isTrue();
    }

    @Test
    void loginAndSignupCountPerIpWithoutStoringTheIp() {
        RateLimitService service = service();
        service.login("200.1.2.3");
        service.login("200.1.2.3");

        assertThat(service.login("200.1.2.3").allowed()).isFalse();
        assertThat(service.login("200.1.2.4").allowed()).isTrue();
        assertThat(service.signup("200.1.2.3").allowed()).isTrue();
        assertThat(service.signup("200.1.2.3").allowed()).isFalse();
        assertThat(service.recovery("200.1.2.3").allowed()).isTrue();
        assertThat(service.recovery("200.1.2.3").allowed()).isFalse();
        assertThat(counter.counters.keySet()).noneMatch(key -> key.contains("200.1.2"));
    }

    @Test
    void cleansWindowsOlderThanOneDay() {
        service().clean();
        assertThat(counter.deletedBefore).isEqualTo(NOW.minus(Duration.ofDays(1)));
    }

    @Test
    void rejectsInvalidRules() {
        assertThatThrownBy(() -> new Rule(0, Duration.ofMinutes(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Rule(5, Duration.ofMillis(10))).isInstanceOf(IllegalArgumentException.class);
    }

    private static final class InMemoryCounter implements UsageCounterPort {

        final Map<String, Integer> counters = new HashMap<>();
        Instant deletedBefore;

        @Override
        public int register(String key, Instant windowStart) {
            return counters.merge(key + "@" + windowStart, 1, Integer::sum);
        }

        @Override
        public void deletePrevious(Instant before) {
            deletedBefore = before;
        }
    }
}
