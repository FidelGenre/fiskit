package com.invoicing.infrastructure.authority.wsaa;

import static com.invoicing.application.port.out.AuthorityAuthenticationException.Reason.AUTHORITY_UNAVAILABLE;

import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.AuthorityAuthenticationPort;
import com.invoicing.domain.certificate.DecryptedCredential;
import com.invoicing.domain.certificate.AuthorityService;
import com.invoicing.domain.certificate.AccessTicket;
import com.invoicing.infrastructure.crypto.AesGcmCipher;
import com.invoicing.infrastructure.persistence.adapter.AccessTicketRepository;
import com.invoicing.infrastructure.persistence.adapter.AccessTicketRepository.WsaaBackoff;
import com.invoicing.infrastructure.persistence.adapter.AccessTicketRepository.EncryptedTicket;
import com.invoicing.infrastructure.persistence.tenancy.TenantTransactions;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Entrega tickets de acceso respetando las reglas de WSAA: reutiliza el ticket vigente, renueva
 * uno solo a la vez entre todas las instancias y espera lo exigido después de cada error.
 *
 * <p>La renovación mantiene una transacción abierta durante la llamada a WSAA para conservar el
 * lock. Ocurre una vez cada 12 horas por credencial y servicio, acotada por los timeouts HTTP.
 * Las demás peticiones no esperan con una conexión tomada: la liberan y vuelven a intentar.
 */
@Service
public class AccessTicketManager implements AuthorityAuthenticationPort {

    private static final Logger log = LoggerFactory.getLogger(AccessTicketManager.class);

    private final TenantTransactions transactions;
    private final AccessTicketRepository repository;
    private final LoginTicketRequestBuilder requestBuilder;
    private final SignerService signer;
    private final WsaaSoapClient client;
    private final LoginTicketResponseParser parser;
    private final AesGcmCipher cipher;
    private final Clock clock;
    private final WsaaProperties properties;

    public AccessTicketManager(
            TenantTransactions transactions,
            AccessTicketRepository repository,
            LoginTicketRequestBuilder requestBuilder,
            SignerService signer,
            WsaaSoapClient client,
            LoginTicketResponseParser parser,
            AesGcmCipher cipher,
            Clock clock,
            WsaaProperties properties) {
        this.transactions = transactions;
        this.repository = repository;
        this.requestBuilder = requestBuilder;
        this.signer = signer;
        this.client = client;
        this.parser = parser;
        this.cipher = cipher;
        this.clock = clock;
        this.properties = properties;
    }

    @Override
    public AccessTicket getTicket(DecryptedCredential credential, AuthorityService service) {
        long limitNanos = System.nanoTime() + properties.renewalWait().toNanos();
        while (true) {
            Result result = transactions.executeInNewTransaction(
                    credential.tenantId(), () -> resolve(credential, service));
            switch (result) {
                case Obtained obtained -> {
                    return obtained.ticket();
                }
                // Se lanza fuera de la transacción para no revertir la espera ya registrada
                case Failed failed -> throw failed.error();
                case RenewalAtProgress inProgress -> waitForRenewal(limitNanos);
            }
        }
    }

    private Result resolve(DecryptedCredential credential, AuthorityService service) {
        Optional<AccessTicket> saved = readTicket(credential, service);
        if (isValid(saved)) {
            return new Obtained(saved.get());
        }
        if (!repository.tryLockRenewal(credential.id(), service)) {
            return new RenewalAtProgress();
        }
        // Otra instancia pudo confirmar un ticket entre la lectura y el lock
        saved = readTicket(credential, service);
        if (isValid(saved)) {
            return new Obtained(saved.get());
        }

        Instant now = clock.instant();
        Optional<WsaaBackoff> backoff = repository.findBackoff(credential.id(), service)
                .filter(e -> now.isBefore(e.until()));
        if (backoff.isPresent()) {
            return useSavedOrFail(saved, backoffError(backoff.get()));
        }
        return renew(credential, service, saved);
    }

    private Result renew(
            DecryptedCredential credential, AuthorityService service, Optional<AccessTicket> saved) {
        // Un error acá es local: La autoridad fiscal no recibió nada y no corresponde registrar una espera
        String cms = signer.sign(
                credential.certificatePem(), credential.privateKeyPem(), requestBuilder.build(service));
        try {
            AccessTicket next = parser.parse(client.loginCms(credential.environment(), cms));
            saveTicket(credential, service, next);
            repository.deleteBackoff(credential.id(), service);
            log.info("Ticket WSAA renovado: credencial={} servicio={} expira={}",
                    credential.id(), service.code(), next.expiresAt());
            return new Obtained(next);
        } catch (AuthorityAuthenticationException e) {
            registerBackoff(credential, service, e);
            return useSavedOrFail(saved, e);
        }
    }

    private void registerBackoff(
            DecryptedCredential credential, AuthorityService service, AuthorityAuthenticationException error) {
        Duration duration = error.retryable()
                ? properties.transientErrorBackoff()
                : properties.permanentErrorBackoff();
        Instant until = clock.instant().plus(duration);
        repository.saveBackoff(credential.tenantId(), credential.id(), service,
                new WsaaBackoff(until, error.reason(), error.authorityCode()));
        log.warn("Fallo al pedir ticket WSAA: credencial={} servicio={} motivo={} codigo={} esperaHasta={}",
                credential.id(), service.code(), error.reason(), error.authorityCode(), until);
    }

    /** Dentro del margen de renovación el ticket anterior todavía sirve, aunque WSAA haya fallado. */
    private Result useSavedOrFail(Optional<AccessTicket> saved, AuthorityAuthenticationException error) {
        return saved.filter(ticket -> !ticket.expired(clock.instant()))
                .<Result>map(Obtained::new)
                .orElseGet(() -> new Failed(error));
    }

    private AuthorityAuthenticationException backoffError(WsaaBackoff backoff) {
        return new AuthorityAuthenticationException(backoff.reason(), backoff.authorityCode(),
                "WSAA en espera hasta " + backoff.until() + " por un error anterior", null);
    }

    private boolean isValid(Optional<AccessTicket> ticket) {
        return ticket.filter(t -> t.valid(clock.instant(), properties.renewalMargin())).isPresent();
    }

    private void waitForRenewal(long limitNanos) {
        if (System.nanoTime() - limitNanos >= 0) {
            throw new AuthorityAuthenticationException(AUTHORITY_UNAVAILABLE, "Se agotó la espera de la renovación del ticket");
        }
        try {
            Thread.sleep(properties.renewalPollInterval());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AuthorityAuthenticationException(AUTHORITY_UNAVAILABLE, "Se interrumpió la espera del ticket", e);
        }
    }

    private Optional<AccessTicket> readTicket(DecryptedCredential credential, AuthorityService service) {
        return repository.find(credential.id(), service).map(encrypted -> new AccessTicket(
                decrypt(encrypted.token(), credential, service, "token"),
                decrypt(encrypted.sign(), credential, service, "sign"),
                encrypted.generatedAt(),
                encrypted.expiresAt()));
    }

    private void saveTicket(
            DecryptedCredential credential, AuthorityService service, AccessTicket ticket) {
        repository.save(credential.tenantId(), credential.id(), service, new EncryptedTicket(
                encrypt(ticket.token(), credential, service, "token"),
                encrypt(ticket.sign(), credential, service, "sign"),
                ticket.generatedAt(),
                ticket.expiresAt()));
    }

    private byte[] encrypt(
            String value, DecryptedCredential credential, AuthorityService service, String field) {
        return cipher.encrypt(
                value.getBytes(StandardCharsets.UTF_8), credential.dek(), context(credential, service, field));
    }

    private String decrypt(
            byte[] value, DecryptedCredential credential, AuthorityService service, String field) {
        return new String(
                cipher.decrypt(value, credential.dek(), context(credential, service, field)),
                StandardCharsets.UTF_8);
    }

    private static byte[] context(
            DecryptedCredential credential, AuthorityService service, String field) {
        return ("access_tickets|" + credential.id() + "|" + service.code() + "|" + field)
                .getBytes(StandardCharsets.UTF_8);
    }

    private sealed interface Result permits Obtained, Failed, RenewalAtProgress {
    }

    private record Obtained(AccessTicket ticket) implements Result {
    }

    private record Failed(AuthorityAuthenticationException error) implements Result {
    }

    private record RenewalAtProgress() implements Result {
    }
}
