package com.invoicing.infrastructure.email;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Para desarrollo: en lugar de enviar, escribe el email en el log. Con {@code logBody} escribe
 * también el texto, así se pueden abrir los enlaces de verificación y recuperación en local.
 *
 * <p>For development: writes the email to the log instead of sending it.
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
            log.info("Email (no enviado, proveedor log) para {}: {}\n{}", email.recipient(), email.subject(), email.text());
        } else {
            log.info("Email (no enviado, proveedor log) para {}: {}", email.recipient(), email.subject());
        }
        return "log_" + UUID.randomUUID();
    }
}
