package com.facturacion.application.port.in;

import com.facturacion.application.command.ContextoTenant;
import java.time.Duration;

/**
 * Límites de uso. Cada llamada cuenta un pedido y dice si entra en el límite.
 *
 * <p>Rate limits. Each call counts one request and says whether it fits within the limit.
 */
public interface LimitarUsoUseCase {

    /** API pública: por empresa y ambiente. / Public API: per company and environment. */
    Consumo api(ContextoTenant contexto);

    /** Intentos de login por IP. / Login attempts per IP. */
    Consumo login(String ip);

    /** Altas de empresa por IP. / Company sign-ups per IP. */
    Consumo alta(String ip);

    /**
     * Pedidos de recuperación y verificación por IP (emails y enlaces). / Password-reset and
     * verification requests per IP.
     */
    Consumo recuperacion(String ip);

    /** Borra contadores viejos; lo llama una tarea programada. / Deletes old counters. */
    void limpiar();

    /**
     * @param restante pedidos que quedan en la ventana (0 si se excedió)
     * @param reinicio tiempo hasta que empieza la próxima ventana
     */
    record Consumo(boolean permitido, int limite, int restante, Duration reinicio) {

        /** @throws LimiteExcedidoException si el pedido no entra en el límite */
        public void exigir() {
            if (!permitido) {
                throw new LimiteExcedidoException(reinicio);
            }
        }
    }
}
