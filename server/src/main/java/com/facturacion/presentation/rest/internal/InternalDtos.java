package com.facturacion.presentation.rest.internal;

import com.facturacion.application.port.in.ConsultarPanelUseCase.EventoFactura;
import com.facturacion.application.port.in.ConsultarPanelUseCase.ResumenPanel;
import com.facturacion.application.port.in.GestionarApiKeysUseCase.ApiKeyResumen;
import com.facturacion.application.port.in.GestionarCredencialesUseCase.CredencialResumen;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.presentation.rest.v1.dto.VoucherType;
import java.time.Instant;
import java.util.Locale;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** JSON de la API interna del dashboard, en snake_case como la API pública. */
final class InternalDtos {

    private InternalDtos() {
    }

    static Ambiente ambiente(String valor) {
        if ("test".equals(valor)) {
            return Ambiente.TEST;
        }
        if ("live".equals(valor)) {
            return Ambiente.LIVE;
        }
        throw new DatosInvalidosException("environment", "El ambiente debe ser test o live");
    }

    static String ambiente(Ambiente ambiente) {
        return ambiente.name().toLowerCase(Locale.ROOT);
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CredentialResponse(String id, String environment, String cuit, Instant validFrom, Instant validUntil,
            String status, Instant createdAt) {

        static CredentialResponse desde(CredencialResumen c) {
            return new CredentialResponse(c.id().toString(), ambiente(c.ambiente()), Long.toString(c.cuit()),
                    c.validoDesde(), c.validoHasta(), c.estado().toLowerCase(Locale.ROOT), c.creadaEn());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ApiKeyResponse(String id, String name, String environment, String prefix, Instant createdAt,
            Instant lastUsedAt, Instant revokedAt, String secret) {

        static ApiKeyResponse desde(ApiKeyResumen k, String secreto) {
            return new ApiKeyResponse(k.id().toString(), k.nombre(), ambiente(k.ambiente()), k.prefijo(),
                    k.creadaEn(), k.ultimoUso(), k.revocadaEn(), secreto);
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CreateApiKeyRequest(String environment, String name) {
    }

    /** @param successRate de 0 a 1; null si todavía no hay facturas finalizadas en el período */
    @JsonNaming(SnakeCaseStrategy.class)
    record SummaryResponse(String environment, Instant periodStart, long invoicesAuthorized,
            long invoicesAuthorizedPrevious, long invoicesRejected, long invoicesInProgress, Double successRate,
            Double successRatePrevious, long monthlyQuota) {

        static SummaryResponse desde(ResumenPanel r) {
            return new SummaryResponse(ambiente(r.ambiente()), r.inicioPeriodo(), r.autorizadas(),
                    r.autorizadasPeriodoAnterior(), r.rechazadas(), r.enCurso(), r.tasaExito(),
                    r.tasaExitoPeriodoAnterior(), r.cuotaMensual());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record EventResponse(long id, String invoiceId, Instant occurredAt, String eventType, String previousStatus,
            String newStatus, String authorityOperation, String errorCode, String message, int pointOfSale,
            VoucherType voucherType, Long number) {

        static EventResponse desde(EventoFactura e) {
            return new EventResponse(e.id(), e.facturaId().toString(), e.ocurrioEn(), e.tipo(),
                    minusculas(e.estadoAnterior()), minusculas(e.estadoNuevo()), e.operacionAutoridad(), e.codigoError(),
                    e.mensaje(), e.puntoVenta(), VoucherType.desde(e.tipoComprobante()), e.numero());
        }

        private static String minusculas(String valor) {
            return valor == null ? null : valor.toLowerCase(Locale.ROOT);
        }
    }
}
