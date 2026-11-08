package com.invoicing.infrastructure.email;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * For development: writes the email to the log instead of sending it. With {@code logBody} it also
 * writes the text, so the verification and reset links can be opened locally.
 */
public class LogEmailProvider implements EmailProvider {

    private static final Logger log = LoggerFactory.getLogger(LogEmailProvider.class);

    private final boolean withBody;

    public LogEmailProvider(boolean withBody) {
        this.withBody = withBody;
    }

    @Override
    public String send(Email email, String idempotencyKey) {
        if (withBody) {
            log.info("Email (not sent, log provider) to {}: {}\n{}", email.recipient(), email.subject(), email.text());
        } else {
            log.info("Email (not sent, log provider) to {}: {}", email.recipient(), email.subject());
        }
        return "log_" + UUID.randomUUID();
    }
}
