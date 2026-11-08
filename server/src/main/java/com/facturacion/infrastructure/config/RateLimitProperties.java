package com.facturacion.infrastructure.config;

import com.facturacion.application.usecase.LimitarUsoService.Limites;
import com.facturacion.application.usecase.LimitarUsoService.Regla;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Límites de uso. / Rate limits.
 *
 * @param apiLive pedidos por ventana a la API pública con claves sk_live_, por empresa
 * @param apiTest lo mismo con claves sk_test_ (homologación es más lenta y más frágil)
 * @param loginPerIp intentos de login por IP y ventana; se suma al bloqueo por cuenta
 * @param signupPerIp altas de empresa por IP y ventana
 * @param recoveryPerIp pedidos de recuperación de contraseña y de verificación por IP y ventana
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

    public Limites limites() {
        return new Limites(new Regla(apiLive, apiWindow), new Regla(apiTest, apiWindow),
                new Regla(loginPerIp, loginWindow), new Regla(signupPerIp, signupWindow),
                new Regla(recoveryPerIp, recoveryWindow));
    }
}
