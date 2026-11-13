package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.CollectionUseCase;
import com.invoicing.application.port.in.ConnectAuthorityUseCase;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.domain.message.Message;
import com.invoicing.presentation.rest.error.ApiErrors;
import com.invoicing.presentation.rest.v1.dto.CreateInvoiceRequest;
import com.invoicing.presentation.rest.v1.dto.InvoiceResponse;
import com.invoicing.presentation.rest.v1.mapper.InvoiceApiMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * Invoices made by hand from the dashboard, for those who do not use the API or a store: the same issue as
 * POST /v1/invoices, plus following the payment of the ones collected later.
 */
@RestController
@RequestMapping(path = "/internal/dashboard/invoices", produces = MediaType.APPLICATION_JSON_VALUE)
public class DashboardInvoicesController {

    private final IssueInvoiceUseCase issueInvoice;
    private final InvoiceApiMapper mapper;
    private final ConnectAuthorityUseCase settings;
    private final ApiErrors errors;
    private final CollectionUseCase collections;
    private final com.invoicing.application.port.in.IssueNoteUseCase notes;

    public DashboardInvoicesController(IssueInvoiceUseCase issueInvoice, InvoiceApiMapper mapper,
            ConnectAuthorityUseCase settings, ApiErrors errors, CollectionUseCase collections,
            com.invoicing.application.port.in.IssueNoteUseCase notes) {
        this.notes = notes;
        this.issueInvoice = issueInvoice;
        this.mapper = mapper;
        this.settings = settings;
        this.errors = errors;
        this.collections = collections;
    }

    /**
     * Issues the invoice; with {@code collection}, it also follows it until it is paid. Answers like
     * POST /v1/invoices: 200 authorized, 202 still in progress, 400 with ARCA's reasons.
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> create(@AuthenticationPrincipal DashboardSession session,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody IssueRequest payload, HttpServletRequest request) {
        TenantContext context = new TenantContext(session.tenantId(), InternalDtos.parseEnvironment(environment));
        CollectionRequest collection = payload.collection();
        if (collection != null && collection.remind() && collection.dueDate() == null) {
            throw new InvalidDataException("due_date", Message.of("collection.autoRemind.dueDate"));
        }
        CreateInvoiceRequest invoice = payload.invoice();
        IssueResult result = issueInvoice.issue(context, new IssueInvoiceCommand(idempotencyKey,
                mapper.toInvoiceData(invoice, pointOfSale(context, invoice)), mapper.toPrintDetails(invoice)));
        InvoiceResponse body = mapper.toResponse(result);

        return switch (result.status()) {
            case AUTHORIZED -> {
                follow(context, result.invoiceId(), collection);
                yield ResponseEntity.ok(body);
            }
            case REJECTED, FAILED -> errors.response(request, HttpStatus.BAD_REQUEST, ApiErrors.AUTHORITY,
                    "invoice_rejected", Message.of("invoice.rejected"), null, body.authorityErrors(), body);
            case PENDING, PROCESSING, RECONCILING -> {
                follow(context, result.invoiceId(), collection);
                yield ResponseEntity.accepted().body(body);
            }
        };
    }

    /**
     * A credit or debit note on an authorized invoice: same receiver and VAT rates, associated to it. Without an
     * amount, a credit note cancels the whole invoice. Answers like issuing an invoice.
     */
    @PostMapping(path = "/{id}/notes", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> note(@AuthenticationPrincipal DashboardSession session, @PathVariable UUID id,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody NoteRequest payload, HttpServletRequest request) {
        TenantContext context = new TenantContext(session.tenantId(), InternalDtos.parseEnvironment(environment));
        com.invoicing.application.port.in.IssueNoteUseCase.Kind kind = switch (payload.kind() == null ? "" : payload.kind()) {
            case "credit" -> com.invoicing.application.port.in.IssueNoteUseCase.Kind.CREDIT;
            case "debit" -> com.invoicing.application.port.in.IssueNoteUseCase.Kind.DEBIT;
            default -> throw new InvalidDataException("kind", Message.of("field.required", "kind"));
        };
        IssueResult result = notes.issue(context, id, kind, payload.amount(), payload.description(),
                !Boolean.FALSE.equals(payload.emailCustomer()), idempotencyKey);
        InvoiceResponse body = mapper.toResponse(result);
        return switch (result.status()) {
            case AUTHORIZED -> ResponseEntity.ok(body);
            case REJECTED, FAILED -> errors.response(request, HttpStatus.BAD_REQUEST, ApiErrors.AUTHORITY,
                    "invoice_rejected", Message.of("invoice.rejected"), null, body.authorityErrors(), body);
            case PENDING, PROCESSING, RECONCILING -> ResponseEntity.accepted().body(body);
        };
    }

    /** Starts following an invoice already issued (for example through the API) until it is paid. */
    @PostMapping(path = "/{id}/collection", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> collection(@AuthenticationPrincipal DashboardSession session, @PathVariable UUID id,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestBody CollectionRequest payload) {
        collections.track(new TenantContext(session.tenantId(), InternalDtos.parseEnvironment(environment)), id,
                payload.dueDate(), payload.remind());
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{id}/paid", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> paid(@AuthenticationPrincipal DashboardSession session, @PathVariable UUID id,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestBody PaidRequest payload) {
        collections.markPaid(new TenantContext(session.tenantId(), InternalDtos.parseEnvironment(environment)), id,
                payload.paid());
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/{id}/remind")
    public ResponseEntity<ReminderSent> remind(@AuthenticationPrincipal DashboardSession session,
            @PathVariable UUID id, @RequestParam(name = "environment", defaultValue = "live") String environment) {
        String to = collections.remind(new TenantContext(session.tenantId(),
                InternalDtos.parseEnvironment(environment)), id);
        return ResponseEntity.accepted().body(new ReminderSent(to));
    }

    private void follow(TenantContext context, UUID invoiceId, CollectionRequest collection) {
        if (collection != null) {
            collections.track(context, invoiceId, collection.dueDate(), collection.remind());
        }
    }

    private int pointOfSale(TenantContext context, CreateInvoiceRequest payload) {
        if (payload.pointOfSale() != null) {
            return payload.pointOfSale();
        }
        return settings.defaultPointOfSale(context.tenantId(), context.environment())
                .orElseThrow(() -> new InvalidDataException("point_of_sale",
                        Message.of("invoice.pointOfSale.missing")));
    }

    /** @param collection null if the customer already paid; otherwise, follow it until it is paid */
    @JsonNaming(SnakeCaseStrategy.class)
    public record IssueRequest(@NotNull @Valid CreateInvoiceRequest invoice, CollectionRequest collection) {
    }

    /** @param dueDate when the customer should pay; null if there is no date */
    @JsonNaming(SnakeCaseStrategy.class)
    public record CollectionRequest(LocalDate dueDate, Boolean autoRemind) {

        /** Off unless asked for. */
        boolean remind() {
            return Boolean.TRUE.equals(autoRemind);
        }
    }

    public record PaidRequest(boolean paid) {
    }

    /**
     * @param kind credit or debit
     * @param amount the note's total; null to cancel the whole invoice with a credit note
     * @param description the line on the PDF; null for a default one
     */
    @JsonNaming(SnakeCaseStrategy.class)
    public record NoteRequest(String kind, java.math.BigDecimal amount, String description, Boolean emailCustomer) {
    }

    public record ReminderSent(String email) {
    }
}
