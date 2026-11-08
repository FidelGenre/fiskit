package com.facturacion.application.port.in;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.domain.factura.TipoComprobante;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ConsultarPanelUseCase {

    /** Métricas del mes en curso, comparadas con el mismo tramo del mes anterior (hora de Argentina). */
    ResumenPanel resumen(SesionPanel sesion, Ambiente ambiente);

    /** Eventos más recientes del historial de facturas, del más nuevo al más viejo. */
    List<EventoFactura> eventos(SesionPanel sesion, Ambiente ambiente, int limite);

    /**
     * @param tasaExito autorizadas sobre autorizadas más rechazadas, de 0 a 1; null si no hubo ninguna
     * @param cuotaMensual facturas incluidas en el plan por mes
     */
    record ResumenPanel(
            Ambiente ambiente,
            Instant inicioPeriodo,
            long autorizadas,
            long autorizadasPeriodoAnterior,
            long rechazadas,
            long enCurso,
            Double tasaExito,
            Double tasaExitoPeriodoAnterior,
            long cuotaMensual) {
    }

    record EventoFactura(
            long id,
            UUID facturaId,
            Instant ocurrioEn,
            String tipo,
            String estadoAnterior,
            String estadoNuevo,
            String operacionAutoridad,
            String codigoError,
            String mensaje,
            int puntoVenta,
            TipoComprobante tipoComprobante,
            Long numero) {
    }
}
