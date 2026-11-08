package com.facturacion.application.usecase;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.command.EmitirFacturaCommand;
import com.facturacion.application.port.in.EmitirFacturaUseCase;
import com.facturacion.application.port.in.ResultadoEmision;
import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.application.port.out.BloqueoNumeracionPort;
import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.FacturaRepository;
import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.application.port.out.FacturacionAutoridadPort.RespuestaCae;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.ServicioAutoridad;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.EstadoFactura;
import com.facturacion.domain.factura.Factura;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Orquesta la emisión de una factura.
 *
 * <p>Invariante: el número se persiste antes de pedir el CAE. Si la respuesta de la autoridad fiscal se pierde, la
 * factura queda en RECONCILING con su número, y antes de volver a emitir se consulta a la autoridad fiscal. Así
 * un reintento nunca genera un segundo comprobante.
 */
public class EmitirFacturaService implements EmitirFacturaUseCase {

    private final CredencialPort credenciales;
    private final AutenticacionAutoridadPort autenticacion;
    private final FacturacionAutoridadPort wsfe;
    private final FacturaRepository facturas;
    private final BloqueoNumeracionPort bloqueo;
    private final Reconciliador reconciliador;

    public EmitirFacturaService(
            CredencialPort credenciales,
            AutenticacionAutoridadPort autenticacion,
            FacturacionAutoridadPort wsfe,
            FacturaRepository facturas,
            BloqueoNumeracionPort bloqueo) {
        this.credenciales = credenciales;
        this.autenticacion = autenticacion;
        this.wsfe = wsfe;
        this.facturas = facturas;
        this.bloqueo = bloqueo;
        this.reconciliador = new Reconciliador(wsfe, facturas);
    }

    @Override
    public ResultadoEmision emitir(ContextoTenant contexto, EmitirFacturaCommand comando) {
        CredencialDescifrada credencial = credenciales.obtenerActiva(contexto.tenantId(), contexto.ambiente());
        Factura factura = facturas.registrar(contexto, credencial.id(), comando.idempotencyKey(), comando.datos());
        if (factura.estado().esFinal()) {
            return ResultadoEmision.desde(factura);
        }

        Emision emision = new Emision(contexto.tenantId(), factura.id(), credencial, comando.datos());
        TicketAcceso ticket = registrandoFallo(emision, "loginCms",
                () -> autenticacion.obtenerTicket(credencial, ServicioAutoridad.WSFE));

        Factura resultado = bloqueo.ejecutarConBloqueo(
                contexto.tenantId(), claveNumeracion(emision), () -> procesar(emision, ticket));
        return ResultadoEmision.desde(resultado);
    }

    /** Se ejecuta con el bloqueo de numeración tomado. */
    private Factura procesar(Emision emision, TicketAcceso ticket) {
        // Releer bajo el bloqueo: otra petición con la misma clave pudo haberla terminado
        Factura actual = facturas.obtener(emision.tenantId(), emision.facturaId());
        if (actual.estado().esFinal()) {
            return actual;
        }
        if (actual.estado() == EstadoFactura.PROCESSING || actual.estado() == EstadoFactura.RECONCILING) {
            Factura reconciliada = reconciliar(emision, ticket, actual);
            if (reconciliada.estado().esFinal()) {
                return reconciliada;
            }
        }

        DatosFactura datos = emision.datos();
        long numero = registrandoFallo(emision, "FECompUltimoAutorizado",
                () -> wsfe.ultimoAutorizado(ticket, emision.credencial(), datos.puntoVenta(), datos.tipo())) + 1;
        facturas.asignarNumero(emision.tenantId(), emision.facturaId(), numero);

        RespuestaCae respuesta;
        try {
            respuesta = wsfe.solicitarCae(ticket, emision.credencial(), datos, numero);
        } catch (FacturacionAutoridadException e) {
            if (e.motivo() == FacturacionAutoridadException.Motivo.RESULTADO_INCIERTO) {
                return facturas.marcarParaReconciliar(emision.tenantId(), emision.facturaId(), e.getMessage());
            }
            // La autoridad fiscal respondió con un error que garantiza que no autorizó el comprobante
            facturas.liberarNumero(emision.tenantId(), emision.facturaId(), describir(e));
            throw e;
        }

        if (respuesta.aprobada()) {
            return facturas.registrarAutorizacion(emision.tenantId(), emision.facturaId(), numero,
                    respuesta.cae(), respuesta.caeVencimiento(), respuesta.observaciones());
        }
        return facturas.registrarRechazo(
                emision.tenantId(), emision.facturaId(), respuesta.errores(), respuesta.observaciones());
    }

    /**
     * Resuelve una factura que pudo haberse enviado. Devuelve AUTHORIZED si la autoridad fiscal la tiene, o PENDING
     * sin número si la autoridad fiscal no la registró y se puede volver a emitir.
     */
    private Factura reconciliar(Emision emision, TicketAcceso ticket, Factura actual) {
        DatosFactura datos = emision.datos();
        return registrandoFallo(emision, "FECompConsultar", () -> reconciliador.reconciliar(
                emision.tenantId(), emision.facturaId(), emision.credencial(), ticket,
                datos.puntoVenta(), datos.tipo(), actual.numero(), Reconciliador.Huella.de(datos)));
    }

    /** Deja constancia en el historial de un fallo al hablar con la autoridad fiscal y lo propaga. */
    private <T> T registrandoFallo(Emision emision, String operacion, Supplier<T> llamada) {
        try {
            return llamada.get();
        } catch (AutenticacionAutoridadException e) {
            facturas.registrarFallo(emision.tenantId(), emision.facturaId(), operacion, e.codigoAutoridad(), e.getMessage());
            throw e;
        } catch (FacturacionAutoridadException e) {
            facturas.registrarFallo(emision.tenantId(), emision.facturaId(), operacion, e.motivo().name(), describir(e));
            throw e;
        }
    }

    private static String describir(FacturacionAutoridadException e) {
        return e.errores().isEmpty() ? e.getMessage() : e.getMessage() + " " + e.errores();
    }

    private static String claveNumeracion(Emision emision) {
        return Reconciliador.claveNumeracion(emision.credencial(), emision.datos().puntoVenta(), emision.datos().tipo());
    }

    private record Emision(UUID tenantId, UUID facturaId, CredencialDescifrada credencial, DatosFactura datos) {
    }
}
