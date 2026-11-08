package com.facturacion.application.port.out;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.factura.DatosFactura;
import com.facturacion.domain.factura.Factura;
import com.facturacion.domain.factura.MensajeAutoridad;
import com.facturacion.domain.factura.TipoComprobante;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistencia de facturas. Cada operación confirma su propia transacción y registra el evento
 * correspondiente en el historial. Las transiciones de estado no permitidas fallan.
 */
public interface FacturaRepository {

    /**
     * Registra la factura como PENDING, o devuelve la existente si la clave de idempotencia ya se usó
     * con los mismos datos.
     *
     * @throws IdempotenciaConflictoException si la clave ya se usó con otros datos
     */
    Factura registrar(ContextoTenant contexto, UUID credencialId, String idempotencyKey, DatosFactura datos);

    Factura obtener(UUID tenantId, UUID facturaId);

    /** Factura del tenant, solo si pertenece al ambiente de la petición. */
    Optional<Factura> buscar(ContextoTenant contexto, UUID facturaId);

    /** PENDING a PROCESSING, con el número que se va a pedir a la autoridad fiscal. */
    Factura asignarNumero(UUID tenantId, UUID facturaId, long numero);

    /** PROCESSING o RECONCILING a AUTHORIZED. */
    Factura registrarAutorizacion(UUID tenantId, UUID facturaId, long numero, String cae,
            LocalDate caeVencimiento, List<MensajeAutoridad> observaciones);

    /** PROCESSING a REJECTED. Libera el número, que la autoridad fiscal no consumió. */
    Factura registrarRechazo(UUID tenantId, UUID facturaId, List<MensajeAutoridad> errores, List<MensajeAutoridad> observaciones);

    /** PROCESSING a RECONCILING. Conserva el número para consultarlo después. */
    Factura marcarParaReconciliar(UUID tenantId, UUID facturaId, String motivo);

    /** PROCESSING o RECONCILING a PENDING, cuando se sabe que la autoridad fiscal no autorizó ese número. */
    Factura liberarNumero(UUID tenantId, UUID facturaId, String motivo);

    /** Registra un fallo en el historial sin cambiar el estado. */
    void registrarFallo(UUID tenantId, UUID facturaId, String operacionAutoridad, String codigo, String mensaje);

    /**
     * Facturas de todos los tenants que quedaron en PROCESSING o RECONCILING sin cambios desde antes de
     * {@code antesDe}: las que pudieron llegar a la autoridad fiscal sin que se conozca el resultado.
     */
    List<FacturaPorReconciliar> buscarPorReconciliar(Instant antesDe, int limite);

    /** Lo necesario para consultar el comprobante y reconocerlo, sin depender del pedido original. */
    record FacturaPorReconciliar(
            UUID tenantId,
            UUID facturaId,
            Ambiente ambiente,
            int puntoVenta,
            TipoComprobante tipo,
            int tipoDocumento,
            long numeroDocumento,
            LocalDate fecha,
            BigDecimal total) {
    }
}
