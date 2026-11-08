package com.invoicing.infrastructure.email;

import com.invoicing.infrastructure.email.EmailOutboxJdbcRepository.Pending;
import com.invoicing.infrastructure.email.EmailProvider.SendFailedException;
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
public class EmailSender {

    static final int MAX_ATTEMPTS = 8;
    static final int BATCH = 20;
    /** Tiempo que un servidor se reserva un email mientras lo envía. */
    static final Duration LEASE = Duration.ofMinutes(5);
    private static final Duration BASE_BACKOFF = Duration.ofSeconds(30);
    private static final Duration MAX_BACKOFF = Duration.ofHours(1);
    private static final Duration RETENTION = Duration.ofDays(30);
    private static final Logger log = LoggerFactory.getLogger(EmailSender.class);

    private final EmailOutboxJdbcRepository outbox;
    private final EmailProvider provider;
    private final Clock clock;

    public EmailSender(EmailOutboxJdbcRepository outbox, EmailProvider provider, Clock clock) {
        this.outbox = outbox;
        this.provider = provider;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.email.send-interval:PT5S}",
            initialDelayString = "${app.email.send-interval:PT5S}")
    public void sendPending() {
        List<Pending> pending = outbox.claim(BATCH, LEASE);
        for (Pending item : pending) {
            send(item);
        }
    }

    /** Una vez por día alcanza; los emails resueltos solo sirven para revisar problemas recientes. */
    @Scheduled(fixedDelayString = "PT24H", initialDelayString = "PT1H")
    void clean() {
        int deleted = outbox.deleteResolved(clock.instant().minus(RETENTION));
        if (deleted > 0) {
            log.info("Se borraron {} emails ya resueltos de la cola", deleted);
        }
    }

    void send(Pending item) {
        try {
            // El id de la cola es la clave de idempotencia: un reintento no duplica el email
            // The outbox id is the idempotency key: a retry does not duplicate the email
            String id = provider.send(item.email(), item.id().toString());
            outbox.markSent(item.id(), id);
        } catch (SendFailedException e) {
            failure(item, e.getMessage(), e.retryable());
        } catch (RuntimeException e) {
            failure(item, e.getClass().getSimpleName() + ": " + e.getMessage(), true);
        }
    }

    private void failure(Pending item, String error, boolean retryable) {
        if (!retryable || item.attempt() >= MAX_ATTEMPTS) {
            log.error("No se pudo enviar el email {} a {} tras {} intentos: {}", item.id(),
                    item.email().recipient(), item.attempt(), error);
            outbox.markFailed(item.id(), error);
            return;
        }
        Duration backoff = backoff(item.attempt());
        log.warn("Falló el envío del email {} (intento {}), se reintenta en {}: {}", item.id(),
                item.attempt(), backoff, error);
        outbox.reschedule(item.id(), clock.instant().plus(backoff), error);
    }

    /** 30 s, 1 min, 2 min, 4 min... hasta 1 hora. */
    static Duration backoff(int attempt) {
        long factor = 1L << Math.min(attempt - 1, 20);
        Duration backoff = BASE_BACKOFF.multipliedBy(factor);
        return backoff.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : backoff;
    }
}
