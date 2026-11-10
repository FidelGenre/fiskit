package com.invoicing.presentation.rest.v1.controller;

import com.invoicing.presentation.rest.error.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.invoicing.domain.message.Message;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.port.in.ConnectAuthorityUseCase;
import com.invoicing.application.port.in.GetInvoiceUseCase;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceDocumentUseCase;
import com.invoicing.presentation.rest.PdfResponses;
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
@Tag(name = "Invoices", description = "Issue electronic vouchers with ARCA and query them.")
public class InvoiceController {

    private final IssueInvoiceUseCase issueInvoice;
    private final GetInvoiceUseCase getInvoice;
    private final InvoiceApiMapper mapper;
    private final ConnectAuthorityUseCase settings;
    private final ApiErrors errors;
    private final InvoiceDocumentUseCase documents;

    public InvoiceController(IssueInvoiceUseCase issueInvoice, GetInvoiceUseCase getInvoice,
            InvoiceApiMapper mapper, ConnectAuthorityUseCase settings, ApiErrors errors,
            InvoiceDocumentUseCase documents) {
        this.documents = documents;
        this.issueInvoice = issueInvoice;
        this.getInvoice = getInvoice;
        this.mapper = mapper;
        this.settings = settings;
        this.errors = errors;
    }

    /**
     * Issues an invoice.
     *
     * <ul>
     *   <li>200: authorized by the tax authority, with number and CAE.
     *   <li>202: not yet known whether the tax authority authorized it; repeat with the same Idempotency-Key.
     *   <li>400: invalid data or tax authority rejection; the error includes the authority's reasons and the invoice.
     * </ul>
     */
    @Operation(operationId = "createInvoice", summary = "Issue an invoice",
            description = """
                    Requests the CAE from ARCA and returns the authorized voucher with its number.

                    Only `voucher_type` and `amounts.total` are always required. Without `receiver` the voucher                     goes to a final consumer, without `concept` it is for products, and without `point_of_sale` the                     default one from the dashboard is used. For types A and B, send `amounts.vat_rate` and the API                     computes the net, the VAT and the breakdown; or send them yourself for full control.

                    Minimal invoice C: `{"voucher_type": "invoice_c", "amounts": {"total": 1500}}`""")
    @ApiResponse(responseCode = "200", description = "Authorized: it has number and CAE.",
            content = @Content(schema = @Schema(implementation = InvoiceResponse.class)))
    @ApiResponse(responseCode = "202", description = "Not final yet. If ARCA is down and you sent an Idempotency-Key, "
            + "FisKit keeps retrying it for 24 h and sends a webhook when it is final; or query it with GET.",
            content = @Content(schema = @Schema(implementation = InvoiceResponse.class)))
    @ApiResponse(responseCode = "400", description = "Invalid data, or ARCA rejected it (error.authority_errors "
            + "has its reasons).", content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @ApiResponse(responseCode = "401", description = "Missing or invalid API key.",
            content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @ApiResponse(responseCode = "402", description = "The CUIT reached its monthly quota of live invoices.",
            content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @ApiResponse(responseCode = "409", description = "Same Idempotency-Key with a different body.",
            content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> create(
            @AuthenticationPrincipal TenantContext context,
            @Parameter(description = "Unique per invoice, for example your sale id. Retrying with the same key "
                    + "returns the same invoice and never issues a duplicate.", example = "sale-8812")
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateInvoiceRequest payload,
            HttpServletRequest request) {
        IssueResult result = issueInvoice.issue(
                context, new IssueInvoiceCommand(idempotencyKey,
                        mapper.toInvoiceData(payload, pointOfSale(context, payload)), mapper.toPrintDetails(payload)));
        InvoiceResponse invoice = mapper.toResponse(result);

        return switch (result.status()) {
            case AUTHORIZED -> ResponseEntity.ok(invoice);
            case REJECTED, FAILED -> errors.response(request, HttpStatus.BAD_REQUEST, ApiErrors.AUTHORITY,
                    "invoice_rejected", Message.of("invoice.rejected"), null, invoice.authorityErrors(), invoice);
            case PENDING, PROCESSING, RECONCILING -> ResponseEntity.accepted().body(invoice);
        };
    }

    private int pointOfSale(TenantContext context, CreateInvoiceRequest payload) {
        if (payload.pointOfSale() != null) {
            return payload.pointOfSale();
        }
        return settings.defaultPointOfSale(context.tenantId(), context.environment())
                .orElseThrow(() -> new InvalidDataException("point_of_sale",
                        Message.of("invoice.pointOfSale.missing")));
    }

    @Operation(operationId = "getInvoice", summary = "Get an invoice",
            description = "Its current status. Use it to follow a 202 until it is final.")
    @ApiResponse(responseCode = "200", description = "The invoice.",
            content = @Content(schema = @Schema(implementation = InvoiceResponse.class)))
    @ApiResponse(responseCode = "404", description = "It does not exist in this environment.",
            content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @GetMapping("/{id}")
    public InvoiceResponse get(@AuthenticationPrincipal TenantContext context, @PathVariable UUID id) {
        return mapper.toResponse(getInvoice.get(context, id));
    }

    @Operation(operationId = "getInvoicePdf", summary = "Download the invoice PDF",
            description = """
                    The printed voucher, ready to send to your customer: issuer and receiver data, lines, totals,
                    CAE and the QR code ARCA requires. Only for authorized invoices. Your company's data (name,
                    address, VAT condition) is filled in once in the dashboard, under Connect with ARCA.""")
    @ApiResponse(responseCode = "200", description = "The PDF.",
            content = @Content(mediaType = "application/pdf", schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "400", description = "The invoice is not authorized.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.Envelope.class)))
    @ApiResponse(responseCode = "404", description = "It does not exist in this environment.",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.Envelope.class)))
    @GetMapping(path = "/{id}/pdf", produces = {MediaType.APPLICATION_PDF_VALUE, MediaType.APPLICATION_JSON_VALUE})
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal TenantContext context, @PathVariable UUID id) {
        return PdfResponses.of(documents.pdf(context, id));
    }

    @Operation(operationId = "emailInvoice", summary = "Email the invoice to the customer",
            description = """
                    Sends the PDF to your customer, from FisKit with replies going to your account email. Without
                    a body it uses receiver.email from the invoice. Invoices issued with receiver.email are emailed
                    automatically once authorized; use this to send them again or to another address (up to 5
                    emails per invoice).""")
    @ApiResponse(responseCode = "202", description = "Queued; it is sent within seconds.")
    @ApiResponse(responseCode = "400", description = "Not authorized, no valid address, or the limit was reached.",
            content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @ApiResponse(responseCode = "404", description = "It does not exist in this environment.",
            content = @Content(schema = @Schema(implementation = ApiError.Envelope.class)))
    @PostMapping(path = "/{id}/email")
    public ResponseEntity<EmailSent> email(@AuthenticationPrincipal TenantContext context, @PathVariable UUID id,
            @RequestBody(required = false) EmailRequest payload) {
        String to = documents.email(context, id, payload == null ? null : payload.email());
        return ResponseEntity.accepted().body(new EmailSent(to));
    }

    /** @param email if omitted, receiver.email from the invoice */
    public record EmailRequest(@Schema(example = "juan@example.com") String email) {
    }

    public record EmailSent(String email) {
    }
}
