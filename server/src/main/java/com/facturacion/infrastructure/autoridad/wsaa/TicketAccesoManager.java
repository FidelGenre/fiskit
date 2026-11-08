package com.facturacion.infrastructure.autoridad.wsaa;

import static com.facturacion.application.port.out.AutenticacionAutoridadException.Motivo.AUTORIDAD_NO_DISPONIBLE;

import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.ServicioAutoridad;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.infrastructure.crypto.AesGcmCipher;
import com.facturacion.infrastructure.persistence.adapter.AccessTicketRepository;
import com.facturacion.infrastructure.persistence.adapter.AccessTicketRepository.EsperaWsaa;
import com.facturacion.infrastructure.persistence.adapter.AccessTicketRepository.TicketCifrado;
import com.facturacion.infrastructure.persistence.tenancy.TenantTransactions;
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
public class TicketAccesoManager implements AutenticacionAutoridadPort {

    private static final Logger log = LoggerFactory.getLogger(TicketAccesoManager.class);

    private final TenantTransactions transactions;
    private final AccessTicketRepository repository;
    private final LoginTicketRequestBuilder requestBuilder;
    private final SignerService signer;
    private final WsaaSoapClient client;
    private final LoginTicketResponseParser parser;
    private final AesGcmCipher cipher;
    private final Clock clock;
    private final WsaaProperties properties;

    public TicketAccesoManager(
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
    public TicketAcceso obtenerTicket(CredencialDescifrada credencial, ServicioAutoridad servicio) {
        long limiteNanos = System.nanoTime() + properties.renewalWait().toNanos();
        while (true) {
            Resultado resultado = transactions.executeInNewTransaction(
                    credencial.tenantId(), () -> resolver(credencial, servicio));
            switch (resultado) {
                case Obtenido obtenido -> {
                    return obtenido.ticket();
                }
                // Se lanza fuera de la transacción para no revertir la espera ya registrada
                case Fallido fallido -> throw fallido.error();
                case RenovacionEnCurso enCurso -> esperarRenovacion(limiteNanos);
            }
        }
    }

    private Resultado resolver(CredencialDescifrada credencial, ServicioAutoridad servicio) {
        Optional<TicketAcceso> guardado = leerTicket(credencial, servicio);
        if (estaVigente(guardado)) {
            return new Obtenido(guardado.get());
        }
        if (!repository.intentarBloquearRenovacion(credencial.id(), servicio)) {
            return new RenovacionEnCurso();
        }
        // Otra instancia pudo confirmar un ticket entre la lectura y el lock
        guardado = leerTicket(credencial, servicio);
        if (estaVigente(guardado)) {
            return new Obtenido(guardado.get());
        }

        Instant ahora = clock.instant();
        Optional<EsperaWsaa> espera = repository.buscarEspera(credencial.id(), servicio)
                .filter(e -> ahora.isBefore(e.hasta()));
        if (espera.isPresent()) {
            return usarGuardadoOFallar(guardado, errorDeEspera(espera.get()));
        }
        return renovar(credencial, servicio, guardado);
    }

    private Resultado renovar(
            CredencialDescifrada credencial, ServicioAutoridad servicio, Optional<TicketAcceso> guardado) {
        // Un error acá es local: La autoridad fiscal no recibió nada y no corresponde registrar una espera
        String cms = signer.firmar(
                credencial.certificadoPem(), credencial.clavePrivadaPem(), requestBuilder.construir(servicio));
        try {
            TicketAcceso nuevo = parser.parsear(client.loginCms(credencial.ambiente(), cms));
            guardarTicket(credencial, servicio, nuevo);
            repository.eliminarEspera(credencial.id(), servicio);
            log.info("Ticket WSAA renovado: credencial={} servicio={} expira={}",
                    credencial.id(), servicio.codigo(), nuevo.expiraEn());
            return new Obtenido(nuevo);
        } catch (AutenticacionAutoridadException e) {
            registrarEspera(credencial, servicio, e);
            return usarGuardadoOFallar(guardado, e);
        }
    }

    private void registrarEspera(
            CredencialDescifrada credencial, ServicioAutoridad servicio, AutenticacionAutoridadException error) {
        Duration duracion = error.reintentable()
                ? properties.transientErrorBackoff()
                : properties.permanentErrorBackoff();
        Instant hasta = clock.instant().plus(duracion);
        repository.guardarEspera(credencial.tenantId(), credencial.id(), servicio,
                new EsperaWsaa(hasta, error.motivo(), error.codigoAutoridad()));
        log.warn("Fallo al pedir ticket WSAA: credencial={} servicio={} motivo={} codigo={} esperaHasta={}",
                credencial.id(), servicio.codigo(), error.motivo(), error.codigoAutoridad(), hasta);
    }

    /** Dentro del margen de renovación el ticket anterior todavía sirve, aunque WSAA haya fallado. */
    private Resultado usarGuardadoOFallar(Optional<TicketAcceso> guardado, AutenticacionAutoridadException error) {
        return guardado.filter(ticket -> !ticket.expirado(clock.instant()))
                .<Resultado>map(Obtenido::new)
                .orElseGet(() -> new Fallido(error));
    }

    private AutenticacionAutoridadException errorDeEspera(EsperaWsaa espera) {
        return new AutenticacionAutoridadException(espera.motivo(), espera.codigoAutoridad(),
                "WSAA en espera hasta " + espera.hasta() + " por un error anterior", null);
    }

    private boolean estaVigente(Optional<TicketAcceso> ticket) {
        return ticket.filter(t -> t.vigente(clock.instant(), properties.renewalMargin())).isPresent();
    }

    private void esperarRenovacion(long limiteNanos) {
        if (System.nanoTime() - limiteNanos >= 0) {
            throw new AutenticacionAutoridadException(AUTORIDAD_NO_DISPONIBLE, "Se agotó la espera de la renovación del ticket");
        }
        try {
            Thread.sleep(properties.renewalPollInterval());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AutenticacionAutoridadException(AUTORIDAD_NO_DISPONIBLE, "Se interrumpió la espera del ticket", e);
        }
    }

    private Optional<TicketAcceso> leerTicket(CredencialDescifrada credencial, ServicioAutoridad servicio) {
        return repository.buscar(credencial.id(), servicio).map(cifrado -> new TicketAcceso(
                descifrar(cifrado.token(), credencial, servicio, "token"),
                descifrar(cifrado.sign(), credencial, servicio, "sign"),
                cifrado.generadoEn(),
                cifrado.expiraEn()));
    }

    private void guardarTicket(
            CredencialDescifrada credencial, ServicioAutoridad servicio, TicketAcceso ticket) {
        repository.guardar(credencial.tenantId(), credencial.id(), servicio, new TicketCifrado(
                cifrar(ticket.token(), credencial, servicio, "token"),
                cifrar(ticket.sign(), credencial, servicio, "sign"),
                ticket.generadoEn(),
                ticket.expiraEn()));
    }

    private byte[] cifrar(
            String valor, CredencialDescifrada credencial, ServicioAutoridad servicio, String campo) {
        return cipher.cifrar(
                valor.getBytes(StandardCharsets.UTF_8), credencial.dek(), contexto(credencial, servicio, campo));
    }

    private String descifrar(
            byte[] valor, CredencialDescifrada credencial, ServicioAutoridad servicio, String campo) {
        return new String(
                cipher.descifrar(valor, credencial.dek(), contexto(credencial, servicio, campo)),
                StandardCharsets.UTF_8);
    }

    private static byte[] contexto(
            CredencialDescifrada credencial, ServicioAutoridad servicio, String campo) {
        return ("access_tickets|" + credencial.id() + "|" + servicio.codigo() + "|" + campo)
                .getBytes(StandardCharsets.UTF_8);
    }

    private sealed interface Resultado permits Obtenido, Fallido, RenovacionEnCurso {
    }

    private record Obtenido(TicketAcceso ticket) implements Resultado {
    }

    private record Fallido(AutenticacionAutoridadException error) implements Resultado {
    }

    private record RenovacionEnCurso() implements Resultado {
    }
}
