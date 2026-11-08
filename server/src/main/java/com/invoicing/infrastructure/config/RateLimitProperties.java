package com.invoicing.infrastructure.config;

import com.invoicing.application.usecase.RateLimitService.Limits;
import com.invoicing.application.usecase.RateLimitService.Rule;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Rate limits.
 *
 * @param apiLive requests per window to the public API with sk_live_ keys, per company
 * @param apiTest the same with sk_test_ keys (testing is slower and more fragile)
 * @param loginPerIp login attempts per IP and window; on top of the per-account lockout
 * @param signupPerIp company sign-ups per IP and window
 * @param recoveryPerIp password-reset and verification requests per IP and window
 */
@Validated
@ConfigurationProperties("app.rate-limits")
public record RateLimitProperties(
        @Positive @DefaultValue("600") int apiLive,
        @Positive @DefaultValue("300") int apiTest,
        @NotNull @DefaultValue("1m") Duration apiWindow,
        @Positive @DefaultValue("30") int loginPerIp,
        @NotNull @DefaultValue("15m") Duration loginWindow,
        @Positive @DefaultValue("5") int signupPerIp,
        @NotNull @DefaultValue("1h") Duration signupWindow,
        @Positive @DefaultValue("10") int recoveryPerIp,
        @NotNull @DefaultValue("1h") Duration recoveryWindow) {

    public Limits limits() {
        return new Limits(new Rule(apiLive, apiWindow), new Rule(apiTest, apiWindow),
                new Rule(loginPerIp, loginWindow), new Rule(signupPerIp, signupWindow),
                new Rule(recoveryPerIp, recoveryWindow));
    }
}
