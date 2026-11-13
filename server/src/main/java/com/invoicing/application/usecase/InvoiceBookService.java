package com.invoicing.application.usecase;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceBookUseCase;
import com.invoicing.application.port.in.InvoiceNotFoundException;
import com.invoicing.application.port.out.InvoiceBookRepository;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.AssociatedVoucher;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.message.Message;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.regex.Pattern;

public class InvoiceBookService implements InvoiceBookUseCase {

    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final InvoiceBookRepository book;
    private final InvoiceRepository invoices;
    private final Clock clock;

    public InvoiceBookService(InvoiceBookRepository book, InvoiceRepository invoices, Clock clock) {
        this.book = book;
        this.invoices = invoices;
        this.clock = clock;
    }

    @Override
    public InvoiceDetail detail(DashboardSession session, Environment environment, UUID invoiceId) {
        UUID tenant = session.tenantId();
        InvoiceRow row = book.invoice(tenant, environment, invoiceId)
                .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        StoredInvoice stored = invoices.findStored(new TenantContext(tenant, environment), invoiceId).orElse(null);
        InvoiceData data = stored == null ? null : stored.data();
        InvoiceRow original = null;
        if (data != null && !data.associatedVouchers().isEmpty()) {
            AssociatedVoucher voucher = data.associatedVouchers().getFirst();
            original = book.voucher(tenant, environment, voucher.type(), voucher.pointOfSale(), voucher.number())
                    .orElse(null);
        }
        return new InvoiceDetail(row, data, stored == null ? null : stored.details(), book.events(tenant, invoiceId),
                book.notesOf(tenant, environment, invoiceId), original);
    }

    @Override
    public BillingOverview billing(DashboardSession session, Environment environment) {
        LocalDate today = LocalDate.now(clock.withZone(ARGENTINA));
        return book.billing(session.tenantId(), environment, today.withDayOfMonth(1), today);
    }

    @Override
    public void updateCustomer(DashboardSession session, Environment environment, DocumentKind documentType,
            long documentNumber, String name, String email, String address) {
        if (documentType == DocumentKind.FINAL_CONSUMER || documentNumber <= 0) {
            throw new InvalidDataException("document_number", Message.of("field.required", "document_number"));
        }
        String cleanEmail = clean("email", email, 254);
        if (cleanEmail != null && !EMAIL.matcher(cleanEmail).matches()) {
            throw new InvalidDataException("email", Message.of("invoice.email.invalid"));
        }
        book.saveCustomer(session.tenantId(), environment, documentType, documentNumber, clean("name", name, 200),
                cleanEmail, clean("address", address, 300));
    }

    private static String clean(String field, String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = value.strip();
        if (clean.length() > max) {
            throw new InvalidDataException(field, Message.of("field.maxLength", max));
        }
        return clean;
    }
}
