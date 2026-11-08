package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import java.time.Duration;

/**
 * Límites de uso. Cada llamada cuenta un pedido y dice si entra en el límite.
 *
 * <p>Rate limits. Each call counts one request and says whether it fits within the limit.
 */
public interface RateLimitUseCase {

    /** API pública: por empresa y ambiente. / Public API: per company and environment. */
    Usage api(TenantContext context);

    /** Intentos de login por IP. / Login attempts per IP. */
    Usage login(String ip);

    /** Altas de empresa por IP. / Company sign-ups per IP. */
    Usage signup(String ip);

    /**
     * Pedidos de recuperación y verificación por IP (emails y enlaces). / Password-reset and
     * verification requests per IP.
     */
    Usage recovery(String ip);

    /** Borra contadores viejos; lo llama una tarea programada. / Deletes old counters. */
    void clean();

    /**
     * @param restante pedidos que quedan en la ventana (0 si se excedió)
     * @param reinicio tiempo hasta que empieza la próxima ventana
     */
    record Usage(boolean allowed, int limit, int remaining, Duration restart) {

        /** @throws LimiteExcedidoException si el pedido no entra en el límite */
        public void require() {
            if (!allowed) {
                throw new RateLimitExceededException(restart);
            }
        }
    }
}
