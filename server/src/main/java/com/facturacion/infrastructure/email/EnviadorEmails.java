package com.facturacion.infrastructure.email;

import com.facturacion.infrastructure.email.BandejaEmailJdbcRepository.Pendiente;
import com.facturacion.infrastructure.email.ProveedorEmail.EnvioFallidoException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Envía los emails de la cola cada pocos segundos, con reintentos espaciados. Puede correr en varios
 * servidores a la vez: cada email lo toma uno solo.
 *
 * <p>Sends queued emails every few seconds, with spaced retries. Safe to run on several servers at
 * once: each email is claimed by only one.
 */
@Component
public class EnviadorEmails {

    static final int MAXIMO_INTENTOS = 8;
    static final int LOTE = 20;
    /** Tiempo que un servidor se reserva un email mientras lo envía. */
    static final Duration RESERVA = Duration.ofMinutes(5);
    private static final Duration ESPERA_BASE = Duration.ofSeconds(30);
    private static final Duration ESPERA_MAXIMA = Duration.ofHours(1);
    private static final Duration CONSERVAR = Duration.ofDays(30);
    private static final Logger log = LoggerFactory.getLogger(EnviadorEmails.class);

    private final BandejaEmailJdbcRepository bandeja;
    private final ProveedorEmail proveedor;
    private final Clock clock;

    public EnviadorEmails(BandejaEmailJdbcRepository bandeja, ProveedorEmail proveedor, Clock clock) {
        this.bandeja = bandeja;
        this.proveedor = proveedor;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.email.send-interval:PT5S}",
            initialDelayString = "${app.email.send-interval:PT5S}")
    public void enviarPendientes() {
        List<Pendiente> pendientes = bandeja.reclamar(LOTE, RESERVA);
        for (Pendiente pendiente : pendientes) {
            enviar(pendiente);
        }
    }

    /** Una vez por día alcanza; los emails resueltos solo sirven para revisar problemas recientes. */
    @Scheduled(fixedDelayString = "PT24H", initialDelayString = "PT1H")
    void limpiar() {
        int borrados = bandeja.borrarResueltos(clock.instant().minus(CONSERVAR));
        if (borrados > 0) {
            log.info("Se borraron {} emails ya resueltos de la cola", borrados);
        }
    }

    void enviar(Pendiente pendiente) {
        try {
            // El id de la cola es la clave de idempotencia: un reintento no duplica el email
            // The outbox id is the idempotency key: a retry does not duplicate the email
            String id = proveedor.enviar(pendiente.email(), pendiente.id().toString());
            bandeja.marcarEnviado(pendiente.id(), id);
        } catch (EnvioFallidoException e) {
            fallo(pendiente, e.getMessage(), e.reintentable());
        } catch (RuntimeException e) {
            fallo(pendiente, e.getClass().getSimpleName() + ": " + e.getMessage(), true);
        }
    }

    private void fallo(Pendiente pendiente, String error, boolean reintentable) {
        if (!reintentable || pendiente.intento() >= MAXIMO_INTENTOS) {
            log.error("No se pudo enviar el email {} a {} tras {} intentos: {}", pendiente.id(),
                    pendiente.email().para(), pendiente.intento(), error);
            bandeja.marcarFallido(pendiente.id(), error);
            return;
        }
        Duration espera = espera(pendiente.intento());
        log.warn("Falló el envío del email {} (intento {}), se reintenta en {}: {}", pendiente.id(),
                pendiente.intento(), espera, error);
        bandeja.reprogramar(pendiente.id(), clock.instant().plus(espera), error);
    }

    /** 30 s, 1 min, 2 min, 4 min... hasta 1 hora. */
    static Duration espera(int intento) {
        long factor = 1L << Math.min(intento - 1, 20);
        Duration espera = ESPERA_BASE.multipliedBy(factor);
        return espera.compareTo(ESPERA_MAXIMA) > 0 ? ESPERA_MAXIMA : espera;
    }
}
