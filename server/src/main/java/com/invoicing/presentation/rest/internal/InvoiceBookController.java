package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceBookUseCase;
import com.invoicing.application.port.in.InvoiceBookUseCase.BillingOverview;
import com.invoicing.application.port.in.InvoiceBookUseCase.InvoiceDetail;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.message.Message;
import com.invoicing.presentation.rest.internal.InternalDtos.EventResponse;
import com.invoicing.presentation.rest.internal.InternalDtos.InvoiceRowResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** One invoice in full, the month's billing at a glance, and corrections to customers. */
@RestController
@RequestMapping(path = "/internal/dashboard", produces = MediaType.APPLICATION_JSON_VALUE)
public class InvoiceBookController {

    private final InvoiceBookUseCase book;

    public InvoiceBookController(InvoiceBookUseCase book) {
        this.book = book;
    }

    @GetMapping("/invoices/{id}")
    public DetailResponse invoice(@AuthenticationPrincipal DashboardSession session, @PathVariable UUID id,
            @RequestParam(name = "environment", defaultValue = "live") String environment) {
        return DetailResponse.from(book.detail(session, InternalDtos.parseEnvironment(environment), id));
    }

    @GetMapping("/billing")
    public BillingResponse billing(@AuthenticationPrincipal DashboardSession session,
            @RequestParam(name = "environment", defaultValue = "live") String environment) {
        return BillingResponse.from(book.billing(session, InternalDtos.parseEnvironment(environment)));
    }

    /** @param type cuit, cuil or dni */
    @PutMapping(path = "/customers/{type}/{number}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> customer(@AuthenticationPrincipal DashboardSession session, @PathVariable String type,
            @PathVariable long number, @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestBody CustomerRequest payload) {
        DocumentKind kind = switch (type) {
            case "cuit" -> DocumentKind.CUIT;
            case "cuil" -> DocumentKind.CUIL;
            case "dni" -> DocumentKind.DNI;
            default -> throw new InvalidDataException("type", Message.of("field.required", "type"));
        };
        book.updateCustomer(session, InternalDtos.parseEnvironment(environment), kind, number, payload.name(),
                payload.email(), payload.address());
        return ResponseEntity.noContent().build();
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record CustomerRequest(String name, String email, String address) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record BillingResponse(LocalDate monthStart, BigDecimal monthAmount, long monthInvoices, long unpaid,
            BigDecimal unpaidAmount, long overdue, BigDecimal overdueAmount, long customers) {

        static BillingResponse from(BillingOverview b) {
            return new BillingResponse(b.monthStart(), b.monthAmount(), b.monthInvoices(), b.unpaid(),
                    b.unpaidAmount(), b.overdue(), b.overdueAmount(), b.customers());
        }
    }

    /**
     * @param concept products, services or products_and_services; null if the stored request cannot be read
     * @param original for a note, the invoice it modifies
     */
    @JsonNaming(SnakeCaseStrategy.class)
    record DetailResponse(InvoiceRowResponse invoice, String concept, PeriodResponse servicePeriod,
            AmountsResponse amounts, List<VatResponse> vatBreakdown, String receiverAddress, int receiverVatConditionId,
            List<ItemResponse> items, String notes, List<EventResponse> events, List<InvoiceRowResponse> notesOnIt,
            InvoiceRowResponse original) {

        static DetailResponse from(InvoiceDetail d) {
            InvoiceData data = d.data();
            PrintDetails details = d.details();
            return new DetailResponse(
                    InvoiceRowResponse.from(d.row()),
                    data == null ? null : data.concept().name().toLowerCase(Locale.ROOT),
                    data == null || data.servicePeriod() == null ? null : new PeriodResponse(
                            data.servicePeriod().from(), data.servicePeriod().until(),
                            data.servicePeriod().paymentDueDate()),
                    data == null ? null : new AmountsResponse(data.amounts().total(), data.amounts().net(),
                            data.amounts().vat(), data.amounts().untaxed(), data.amounts().exempt()),
                    data == null ? List.of() : data.vatBreakdown().stream()
                            .map(v -> new VatResponse(v.rate().percentage().stripTrailingZeros().toPlainString(),
                                    v.taxableBase(), v.amount()))
                            .toList(),
                    details == null ? null : details.receiverAddress(),
                    data == null ? 0 : data.receiver().vatConditionId(),
                    details == null ? List.of() : details.items().stream()
                            .map(i -> new ItemResponse(i.description(), i.quantity(), i.unitPrice()))
                            .toList(),
                    details == null ? null : details.notes(),
                    d.events().stream().map(EventResponse::from).toList(),
                    d.notes().stream().map(InvoiceRowResponse::from).toList(),
                    d.original() == null ? null : InvoiceRowResponse.from(d.original()));
        }
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record PeriodResponse(LocalDate from, LocalDate to, LocalDate paymentDueDate) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record AmountsResponse(BigDecimal total, BigDecimal net, BigDecimal vat, BigDecimal untaxed, BigDecimal exempt) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record VatResponse(String rate, BigDecimal taxableBase, BigDecimal amount) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    record ItemResponse(String description, BigDecimal quantity, BigDecimal unitPrice) {
    }
}
