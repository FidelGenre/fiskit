package com.invoicing.infrastructure.email;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Email delivery.
 *
 * @param provider {@code log} only writes to the log (development); {@code resend} sends with Resend
 * @param from sender, for example {@code Fiskit <no-reply@fiskit.com.ar>}; the domain must be
 *     verified in Resend
 * @param replyTo where replies go (the sender is no-reply); optional
 * @param resendApiKey Resend API key (starts with re_); required with provider resend
 * @param logBody with provider log, also writes the body (with the links). Local only: the links are
 *     single-use and must not end up in real logs
 */
@Validated
@ConfigurationProperties("app.email")
public record EmailProperties(
        @NotNull @DefaultValue("log") Provider provider,
        @NotBlank @DefaultValue("Fiskit <no-reply@fiskit.com.ar>") String from,
        String replyTo,
        String resendApiKey,
        @DefaultValue("false") boolean logBody) {

    public EmailProperties {
        if (provider == Provider.RESEND && (resendApiKey == null || resendApiKey.isBlank())) {
            throw new IllegalArgumentException("RESEND_API_KEY is missing for app.email.provider=resend");
        }
    }

    /** Never prints the key. */
    @Override
    public String toString() {
        return "EmailProperties[provider=" + provider + ", from=" + from + ", replyTo=" + replyTo + "]";
    }

    public enum Provider {
        LOG,
        RESEND
    }
}
