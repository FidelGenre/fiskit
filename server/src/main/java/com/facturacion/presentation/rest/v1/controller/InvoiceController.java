package com.facturacion.presentation.rest.v1.controller;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.command.EmitirFacturaCommand;
import com.facturacion.application.port.in.ConectarAutoridadUseCase;
import com.facturacion.application.port.in.ConsultarFacturaUseCase;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.EmitirFacturaUseCase;
import com.facturacion.application.port.in.ResultadoEmision;
import com.facturacion.presentation.rest.error.ApiErrors;
import com.facturacion.presentation.rest.v1.dto.CreateInvoiceRequest;
import com.facturacion.presentation.rest.v1.dto.InvoiceResponse;
import com.facturacion.presentation.rest.v1.mapper.InvoiceApiMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/v1/invoices", produces = MediaType.APPLICATION_JSON_VALUE)
public class InvoiceController {

    private final EmitirFacturaUseCase emitirFactura;
    private final ConsultarFacturaUseCase consultarFactura;
    private final InvoiceApiMapper mapper;
    private final ConectarAutoridadUseCase configuracion;
    private final ApiErrors errores;

    public InvoiceController(EmitirFacturaUseCase emitirFactura, ConsultarFacturaUseCase consultarFactura,
            InvoiceApiMapper mapper, ConectarAutoridadUseCase configuracion, ApiErrors errores) {
        this.emitirFactura = emitirFactura;
        this.consultarFactura = consultarFactura;
        this.mapper = mapper;
        this.configuracion = configuracion;
        this.errores = errores;
    }

    /**
     * Emite una factura.
     *
     * <ul>
     *   <li>200: autorizada por la autoridad fiscal, con número y CAE.
     *   <li>202: no se sabe todavía si la autoridad fiscal la autorizó; repetir con la misma Idempotency-Key.
     *   <li>400: datos inválidos o rechazo de la autoridad fiscal; el error incluye los motivos de la autoridad fiscal y la factura.
     * </ul>
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> crear(
            @AuthenticationPrincipal ContextoTenant contexto,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateInvoiceRequest pedido,
            HttpServletRequest request) {
        ResultadoEmision resultado = emitirFactura.emitir(
                contexto, new EmitirFacturaCommand(idempotencyKey, mapper.aDatosFactura(pedido, puntoVenta(contexto, pedido))));
        InvoiceResponse factura = mapper.aRespuesta(resultado);

        return switch (resultado.estado()) {
            case AUTHORIZED -> ResponseEntity.ok(factura);
            case REJECTED, FAILED -> errores.respuesta(request, HttpStatus.BAD_REQUEST, ApiErrors.AUTHORITY,
                    "invoice_rejected", "La autoridad fiscal rechazó la factura", null, factura.authorityErrors(), factura);
            case PENDING, PROCESSING, RECONCILING -> ResponseEntity.accepted().body(factura);
        };
    }

    private int puntoVenta(ContextoTenant contexto, CreateInvoiceRequest pedido) {
        if (pedido.pointOfSale() != null) {
            return pedido.pointOfSale();
        }
        return configuracion.puntoVentaPorDefecto(contexto.tenantId(), contexto.ambiente())
                .orElseThrow(() -> new DatosInvalidosException("point_of_sale",
                        "Falta point_of_sale. También podés elegir un punto de venta por defecto en el dashboard."));
    }

    @GetMapping("/{id}")
    public InvoiceResponse obtener(@AuthenticationPrincipal ContextoTenant contexto, @PathVariable UUID id) {
        return mapper.aRespuesta(consultarFactura.obtener(contexto, id));
    }
}
