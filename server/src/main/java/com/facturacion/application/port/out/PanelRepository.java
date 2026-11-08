package com.facturacion.application.port.out;

import com.facturacion.application.port.in.ConsultarPanelUseCase.EventoFactura;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Consultas de solo lectura para el dashboard. */
public interface PanelRepository {

    /** Facturas creadas en [desde, hasta), agrupadas por resultado. */
    Conteo contar(UUID tenantId, Ambiente ambiente, Instant desde, Instant hasta);

    List<EventoFactura> eventosRecientes(UUID tenantId, Ambiente ambiente, int limite);

    record Conteo(long autorizadas, long rechazadas, long enCurso) {
    }
}
