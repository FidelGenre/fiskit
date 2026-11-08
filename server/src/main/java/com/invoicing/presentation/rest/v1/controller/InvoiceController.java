package com.invoicing.presentation.rest.v1.controller;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.port.in.ConnectAuthorityUseCase;
import com.invoicing.application.port.in.GetInvoiceUseCase;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.presentation.rest.error.ApiErrors;
import com.invoicing.presentation.rest.v1.dto.CreateInvoiceRequest;
import com.invoicing.presentation.rest.v1.dto.InvoiceResponse;
import com.invoicing.presentation.rest.v1.mapper.InvoiceApiMapper;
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

    private final IssueInvoiceUseCase issueInvoice;
    private final GetInvoiceUseCase getInvoice;
    private final InvoiceApiMapper mapper;
    private final ConnectAuthorityUseCase settings;
    private final ApiErrors errors;

    public InvoiceController(IssueInvoiceUseCase issueInvoice, GetInvoiceUseCase getInvoice,
            InvoiceApiMapper mapper, ConnectAuthorityUseCase settings, ApiErrors errors) {
        this.issueInvoice = issueInvoice;
        this.getInvoice = getInvoice;
        this.mapper = mapper;
        this.settings = settings;
        this.errors = errors;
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
    public ResponseEntity<?> create(
            @AuthenticationPrincipal TenantContext context,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateInvoiceRequest payload,
            HttpServletRequest request) {
        IssueResult result = issueInvoice.issue(
                context, new IssueInvoiceCommand(idempotencyKey, mapper.toInvoiceData(payload, pointOfSale(context, payload))));
        InvoiceResponse invoice = mapper.toResponse(result);

        return switch (result.status()) {
            case AUTHORIZED -> ResponseEntity.ok(invoice);
            case REJECTED, FAILED -> errors.response(request, HttpStatus.BAD_REQUEST, ApiErrors.AUTHORITY,
                    "invoice_rejected", "La autoridad fiscal rechazó la factura", null, invoice.authorityErrors(), invoice);
            case PENDING, PROCESSING, RECONCILING -> ResponseEntity.accepted().body(invoice);
        };
    }

    private int pointOfSale(TenantContext context, CreateInvoiceRequest payload) {
        if (payload.pointOfSale() != null) {
            return payload.pointOfSale();
        }
        return settings.defaultPointOfSale(context.tenantId(), context.environment())
                .orElseThrow(() -> new InvalidDataException("point_of_sale",
                        "Falta point_of_sale. También podés elegir un punto de venta por defecto en el dashboard."));
    }

    @GetMapping("/{id}")
    public InvoiceResponse get(@AuthenticationPrincipal TenantContext context, @PathVariable UUID id) {
        return mapper.toResponse(getInvoice.get(context, id));
    }
}
