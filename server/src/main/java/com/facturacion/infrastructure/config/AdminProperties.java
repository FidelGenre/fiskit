package com.facturacion.infrastructure.config;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Admins de la plataforma. / Platform admins.
 *
 * @param sessionDuration vida de una sesión de admin; más corta que la de las empresas
 * @param bootstrapEmail si está, al arrancar se crea un admin con este email (si no existe)
 * @param bootstrapName nombre de ese admin
 * @param bootstrapPassword contraseña inicial; conviene quitarla del entorno después del primer
 *     arranque. Nunca cambia la de un admin que ya existe
 */
@Validated
@ConfigurationProperties("app.admin")
public record AdminProperties(
        @NotNull @DefaultValue("8h") Duration sessionDuration,
        String bootstrapEmail,
        @DefaultValue("Admin") String bootstrapName,
        String bootstrapPassword) {

    /** Nunca imprime la contraseña. / Never prints the password. */
    @Override
    public String toString() {
        return "AdminProperties[sessionDuration=" + sessionDuration + ", bootstrapEmail=" + bootstrapEmail + "]";
    }
}
