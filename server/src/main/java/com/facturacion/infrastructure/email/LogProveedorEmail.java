package com.facturacion.infrastructure.email;

import com.facturacion.application.port.out.BandejaEmailPort.Email;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Para desarrollo: en lugar de enviar, escribe el email en el log. Con {@code logBody} escribe
 * también el texto, así se pueden abrir los enlaces de verificación y recuperación en local.
 *
 * <p>For development: writes the email to the log instead of sending it.
 */
public class LogProveedorEmail implements ProveedorEmail {

    private static final Logger log = LoggerFactory.getLogger(LogProveedorEmail.class);

    private final boolean conCuerpo;

    public LogProveedorEmail(boolean conCuerpo) {
        this.conCuerpo = conCuerpo;
    }

    @Override
    public String enviar(Email email, String claveIdempotencia) {
        if (conCuerpo) {
            log.info("Email (no enviado, proveedor log) para {}: {}\n{}", email.para(), email.asunto(), email.texto());
        } else {
            log.info("Email (no enviado, proveedor log) para {}: {}", email.para(), email.asunto());
        }
        return "log_" + UUID.randomUUID();
    }
}
