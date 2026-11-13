package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.RateLimitUseCase;
import com.invoicing.application.port.out.UsageCounterPort;
import com.invoicing.domain.certificate.Environment;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Fixed-window limits: counts each key's requests in consecutive windows of equal length. It is
 * simple and costs one write per request; the trade-off is that up to twice the limit may pass around
 * a window boundary, which is acceptable for these limits.
 */
public class RateLimitService implements RateLimitUseCase {

    /** The longest windows last one hour; one day of margin is enough to delete them. */
    private static final Duration RETENTION = Duration.ofDays(1);

    private final UsageCounterPort counter;
    private final Clock clock;
    private final Limits limits;

    public RateLimitService(UsageCounterPort counter, Clock clock, Limits limits) {
        this.counter = counter;
        this.clock = clock;
        this.limits = Objects.requireNonNull(limits, "limits");
    }

    @Override
    public Usage api(TenantContext context) {
        Rule rule = context.environment() == Environment.LIVE ? limits.apiLive() : limits.apiTest();
        return consume("api:" + context.tenantId() + ":" + context.environment(), rule);
    }

    @Override
    public Usage login(String ip) {
        return consume("login:" + fingerprintIp(ip), limits.login());
    }

    @Override
    public Usage signup(String ip) {
        return consume("signup:" + fingerprintIp(ip), limits.signup());
    }

    @Override
    public Usage recovery(String ip) {
        return consume("recovery:" + fingerprintIp(ip), limits.recovery());
    }

    @Override
    public Usage contact(String ip) {
        return consume("contact:" + fingerprintIp(ip), limits.signup());
    }

    @Override
    public void clean() {
        counter.deletePrevious(clock.instant().minus(RETENTION));
    }

    private Usage consume(String key, Rule rule) {
        Instant now = clock.instant();
        long length = rule.window().toMillis();
        Instant start = Instant.ofEpochMilli(Math.floorDiv(now.toEpochMilli(), length) * length);
        int used = counter.register(key, start);
        Duration restart = Duration.between(now, start.plusMillis(length));
        return new Usage(used <= rule.maximum(), rule.maximum(), Math.max(0, rule.maximum() - used), restart);
    }

    /** IPs are personal data: only a hash is stored, not the IP. */
    private static String fingerprintIp(String ip) {
        String value = ip == null || ip.isBlank() ? "desconocida" : ip.strip();
        return HexFormat.of().formatHex(AuthenticateApiKeyService.sha256(value)).substring(0, 32);
    }

    /** @param maximum requests allowed per window */
    public record Rule(int maximum, Duration window) {

        public Rule {
            if (maximum < 1 || window == null || window.toMillis() < 1000) {
                throw new IllegalArgumentException("Invalid limit rule: " + maximum + " per " + window);
            }
        }
    }

    public record Limits(Rule apiLive, Rule apiTest, Rule login, Rule signup, Rule recovery) {
    }
}
