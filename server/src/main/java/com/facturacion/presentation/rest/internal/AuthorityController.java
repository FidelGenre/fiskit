package com.facturacion.presentation.rest.internal;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.ConectarAutoridadUseCase;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.Configuracion;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.GenerarSolicitudCommand;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.PasoConexion;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.ResultadoConexion;
import com.facturacion.application.port.in.ConectarAutoridadUseCase.SolicitudCertificado;
import com.facturacion.application.port.out.FacturacionAutoridadPort.PuntoVentaAutoridad;
import com.facturacion.application.port.out.SolicitudCertificadoRepository.SolicitudPendiente;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** Asistente de conexión con la autoridad fiscal: pedido de certificado, prueba de conexión y valores por defecto. */
@RestController
@RequestMapping(path = "/internal/authority", produces = MediaType.APPLICATION_JSON_VALUE)
public class AuthorityController {

    private final ConectarAutoridadUseCase conectar;

    public AuthorityController(ConectarAutoridadUseCase conectar) {
        this.conectar = conectar;
    }

    @GetMapping("/settings")
    public SettingsResponse configuracion(@AuthenticationPrincipal SesionPanel sesion) {
        return SettingsResponse.desde(conectar.configuracion(sesion));
    }

    @PutMapping(path = "/settings/{environment}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public SettingsResponse guardar(@AuthenticationPrincipal SesionPanel sesion, @PathVariable String environment,
            @RequestBody SettingsRequest pedido) {
        conectar.guardarPuntoVentaPorDefecto(sesion, InternalDtos.ambiente(environment), pedido.defaultPointOfSale());
        return SettingsResponse.desde(conectar.configuracion(sesion));
    }

    /** La clave privada queda guardada cifrada en el servidor; solo se devuelve el CSR. */
    @PostMapping(path = "/certificate-requests", consumes = MediaType.APPLICATION_JSON_VALUE)
    public CsrResponse generarSolicitud(@AuthenticationPrincipal SesionPanel sesion, @RequestBody CsrRequest pedido) {
        SolicitudCertificado solicitud = conectar.generarSolicitud(sesion, new GenerarSolicitudCommand(
                InternalDtos.ambiente(pedido.environment()), pedido.cuit(), pedido.companyName(), pedido.alias()));
        return new CsrResponse(solicitud.csrPem(), solicitud.nombreArchivo());
    }

    @PostMapping(path = "/connection-test", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ConnectionTestResponse probar(@AuthenticationPrincipal SesionPanel sesion,
            @RequestBody ConnectionTestRequest pedido) {
        return ConnectionTestResponse.desde(conectar.probarConexion(sesion, InternalDtos.ambiente(pedido.environment())));
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record SettingsRequest(Integer defaultPointOfSale) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CsrRequest(String environment, String cuit, String companyName, String alias) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CsrResponse(String csr, String filename) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ConnectionTestRequest(String environment) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record SettingsResponse(DefaultPointOfSale defaultPointOfSale, List<PendingRequest> pendingRequests) {

        static SettingsResponse desde(Configuracion c) {
            return new SettingsResponse(
                    new DefaultPointOfSale(c.puntosVentaPorDefecto().get(Ambiente.TEST),
                            c.puntosVentaPorDefecto().get(Ambiente.LIVE)),
                    c.solicitudesPendientes().stream().map(PendingRequest::desde).toList());
        }
    }

    record DefaultPointOfSale(Integer test, Integer live) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record PendingRequest(String environment, String cuit, String alias, Instant createdAt, Instant expiresAt) {

        static PendingRequest desde(SolicitudPendiente s) {
            return new PendingRequest(InternalDtos.ambiente(s.ambiente()), Long.toString(s.cuit()), s.alias(),
                    s.creadaEn(), s.expiraEn());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ConnectionTestResponse(boolean ok, List<Step> steps, List<PointOfSale> pointsOfSale) {

        static ConnectionTestResponse desde(ResultadoConexion r) {
            return new ConnectionTestResponse(r.exitosa(), r.pasos().stream().map(Step::desde).toList(),
                    r.puntosVenta().stream().map(PointOfSale::desde).toList());
        }
    }

    /** @param status ok, error o skipped */
    @JsonNaming(SnakeCaseStrategy.class)
    record Step(String key, String status, String detail, String authorityCode) {

        static Step desde(PasoConexion p) {
            String estado = switch (p.estado()) {
                case OK -> "ok";
                case ERROR -> "error";
                case OMITIDO -> "skipped";
            };
            return new Step(p.clave(), estado, p.detalle(), p.codigoAutoridad());
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record PointOfSale(int number, String emissionType, boolean blocked, LocalDate droppedOn, boolean enabled) {

        static PointOfSale desde(PuntoVentaAutoridad p) {
            return new PointOfSale(p.numero(), p.tipoEmision() == null ? null : p.tipoEmision().toUpperCase(Locale.ROOT),
                    p.bloqueado(), p.baja(), p.habilitado());
        }
    }
}
