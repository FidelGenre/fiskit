package com.facturacion.application.port.out;

import com.facturacion.domain.certificado.CredencialDescifrada;
import com.facturacion.domain.certificado.TicketAcceso;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.TipoComprobante;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Facturación electrónica de la autoridad fiscal (WSFEv1). Todas las operaciones fallan con {@link FacturacionAutoridadException}. */
public interface FacturacionAutoridadPort {

    /** Último número autorizado para el punto de venta y tipo; 0 si todavía no hay ninguno. */
    long ultimoAutorizado(TicketAcceso ticket, CredencialDescifrada credencial, int puntoVenta, TipoComprobante tipo);

    /**
     * Pide el CAE de un comprobante. Un rechazo de la autoridad fiscal vuelve como respuesta no aprobada; la
     * excepción con motivo RESULTADO_INCIERTO indica que la autoridad fiscal pudo haberlo autorizado.
     */
    RespuestaCae solicitarCae(
            TicketAcceso ticket, CredencialDescifrada credencial, DatosFactura datos, long numero);

    /** Comprobante autorizado con ese número, o vacío si la autoridad fiscal no lo tiene registrado. */
    Optional<ComprobanteRegistrado> consultar(
            TicketAcceso ticket, CredencialDescifrada credencial, int puntoVenta, TipoComprobante tipo, long numero);

    /** Puntos de venta que la empresa dio de alta para web services. En homologación la lista suele venir vacía. */
    List<PuntoVentaAutoridad> puntosVenta(TicketAcceso ticket, CredencialDescifrada credencial);

    /**
     * @param tipoEmision por ejemplo CAE o CAEA
     * @param baja fecha de baja, o null si sigue vigente
     */
    record PuntoVentaAutoridad(int numero, String tipoEmision, boolean bloqueado, LocalDate baja) {

        public boolean habilitado() {
            return !bloqueado && baja == null;
        }
    }

    record RespuestaCae(
            boolean aprobada,
            String cae,
            LocalDate caeVencimiento,
            List<MensajeAutoridad> observaciones,
            List<MensajeAutoridad> errores) {

        public RespuestaCae {
            observaciones = List.copyOf(observaciones);
            errores = List.copyOf(errores);
        }
    }

    record ComprobanteRegistrado(
            long numero,
            int tipoDocumento,
            long numeroDocumento,
            LocalDate fecha,
            BigDecimal total,
            String cae,
            LocalDate caeVencimiento) {
    }
}
