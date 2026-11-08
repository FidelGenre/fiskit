package com.facturacion.application.usecase;

import com.facturacion.application.port.in.ReconciliarFacturasUseCase;
import com.facturacion.application.port.out.AutenticacionAutoridadPort;
import com.facturacion.application.port.out.BloqueoNumeracionPort;
import com.facturacion.application.port.out.CredencialPort;
import com.facturacion.application.port.out.FacturaRepository;
import com.facturacion.application.port.out.FacturaRepository.FacturaPorReconciliar;
import com.facturacion.application.port.out.FacturacionAutoridadPort;
import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.ServicioAutoridad;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.EstadoFactura;
import com.facturacion.domain.factura.Factura;
import java.time.Clock;
import java.time.Duration;

/**
 * Reconciliación en segundo plano. Sin esto, una factura con resultado incierto solo se resolvía si
 * el cliente reintentaba con la misma clave de idempotencia.
 *
 * <p>Concurrencia: cada factura se procesa con el mismo bloqueo de numeración que la emisión y se
 * relee bajo ese bloqueo, así que varias instancias pueden correrlo a la vez sin pisarse.
 */
public class ReconciliarFacturasService implements ReconciliarFacturasUseCase {

    private final CredencialPort credenciales;
    private final AutenticacionAutoridadPort autenticacion;
    private final FacturaRepository facturas;
    private final BloqueoNumeracionPort bloqueo;
    private final Reconciliador reconciliador;
    private final Clock clock;
    private final Duration antiguedadMinima;
    private final int tamanioLote;

    /**
     * @param antiguedadMinima solo se tocan facturas sin cambios desde hace este tiempo, para no
     *     competir con una emisión en curso
     * @param tamanioLote máximo de facturas por ejecución, para acotar el tiempo de cada pasada
     */
    public ReconciliarFacturasService(CredencialPort credenciales, AutenticacionAutoridadPort autenticacion,
            FacturacionAutoridadPort wsfe, FacturaRepository facturas, BloqueoNumeracionPort bloqueo,
            Clock clock, Duration antiguedadMinima, int tamanioLote) {
        this.credenciales = credenciales;
        this.autenticacion = autenticacion;
        this.facturas = facturas;
        this.bloqueo = bloqueo;
        this.reconciliador = new Reconciliador(wsfe, facturas);
        this.clock = clock;
        this.antiguedadMinima = antiguedadMinima;
        this.tamanioLote = tamanioLote;
    }

    @Override
    public Resumen reconciliarPendientes() {
        int autorizadas = 0;
        int liberadas = 0;
        int fallidas = 0;
        for (FacturaPorReconciliar factura : facturas.buscarPorReconciliar(clock.instant().minus(antiguedadMinima), tamanioLote)) {
            try {
                EstadoFactura estado = reconciliar(factura).estado();
                if (estado == EstadoFactura.AUTHORIZED) {
                    autorizadas++;
                } else if (estado == EstadoFactura.PENDING) {
                    liberadas++;
                }
            } catch (RuntimeException e) {
                // La factura queda como estaba y se reintenta en la próxima pasada. No se registra en
                // el historial para no llenarlo mientras la autoridad fiscal esté caída.
                fallidas++;
            }
        }
        return new Resumen(autorizadas, liberadas, fallidas);
    }

    private Factura reconciliar(FacturaPorReconciliar factura) {
        CredencialDescifrada credencial = credenciales.obtenerActiva(factura.tenantId(), factura.ambiente());
        TicketAcceso ticket = autenticacion.obtenerTicket(credencial, ServicioAutoridad.WSFE);
        String clave = Reconciliador.claveNumeracion(credencial, factura.puntoVenta(), factura.tipo());

        return bloqueo.ejecutarConBloqueo(factura.tenantId(), clave, () -> {
            // Releer bajo el bloqueo: una emisión o otra instancia pudo haberla resuelto
            Factura actual = facturas.obtener(factura.tenantId(), factura.facturaId());
            if (actual.estado() != EstadoFactura.PROCESSING && actual.estado() != EstadoFactura.RECONCILING) {
                return actual;
            }
            return reconciliador.reconciliar(factura.tenantId(), factura.facturaId(), credencial, ticket,
                    factura.puntoVenta(), factura.tipo(), actual.numero(), Reconciliador.Huella.de(factura));
        });
    }
}
