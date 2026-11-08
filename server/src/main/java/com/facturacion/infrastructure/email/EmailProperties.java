package com.facturacion.infrastructure.email;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Envío de emails. / Email delivery.
 *
 * @param provider {@code log} solo escribe en el log (desarrollo); {@code resend} envía con Resend
 * @param from remitente, por ejemplo {@code Fiskit <no-reply@fiskit.ar>}; el dominio tiene que estar
 *     verificado en Resend
 * @param resendApiKey clave de la API de Resend (empieza con re_); obligatoria con provider resend
 * @param logBody con provider log, escribe también el cuerpo (con los enlaces). Solo en local: los
 *     enlaces son de un solo uso y no deben quedar en logs reales
 */
@Validated
@ConfigurationProperties("app.email")
public record EmailProperties(
        @NotNull @DefaultValue("log") Proveedor provider,
        @NotBlank @DefaultValue("Fiskit <no-reply@fiskit.ar>") String from,
        String resendApiKey,
        @DefaultValue("false") boolean logBody) {

    public EmailProperties {
        if (provider == Proveedor.RESEND && (resendApiKey == null || resendApiKey.isBlank())) {
            throw new IllegalArgumentException("Con app.email.provider=resend falta RESEND_API_KEY");
        }
    }

    /** Nunca imprime la clave. / Never prints the key. */
    @Override
    public String toString() {
        return "EmailProperties[provider=" + provider + ", from=" + from + "]";
    }

    public enum Proveedor {
        LOG,
        RESEND
    }
}
