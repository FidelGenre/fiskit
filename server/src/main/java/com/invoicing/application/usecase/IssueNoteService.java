package com.invoicing.application.usecase;

import com.invoicing.application.command.IssueInvoiceCommand;
import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceNotFoundException;
import com.invoicing.application.port.in.IssueInvoiceUseCase;
import com.invoicing.application.port.in.IssueNoteUseCase;
import com.invoicing.application.port.in.IssueResult;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.InvoiceCollectionRepository;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.AssociatedVoucher;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.ServicePeriod;
import com.invoicing.domain.invoice.VatLine;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.domain.message.Message;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public class IssueNoteService implements IssueNoteUseCase {

    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    private final InvoiceRepository invoices;
    private final CredentialPort credentials;
    private final IssueInvoiceUseCase issuer;
    private final InvoiceCollectionRepository collections;
    private final Clock clock;
    private final com.invoicing.application.port.out.InvoiceBookRepository book;

    public IssueNoteService(InvoiceRepository invoices, CredentialPort credentials, IssueInvoiceUseCase issuer,
            InvoiceCollectionRepository collections, com.invoicing.application.port.out.InvoiceBookRepository book,
            Clock clock) {
        this.book = book;
        this.invoices = invoices;
        this.credentials = credentials;
        this.issuer = issuer;
        this.collections = collections;
        this.clock = clock;
    }

    @Override
    public IssueResult issue(TenantContext context, UUID invoiceId, Kind kind, BigDecimal amount, String description,
            boolean emailCustomer, String idempotencyKey) {
        StoredInvoice stored = invoices.findStored(context, invoiceId)
                .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        Invoice original = stored.invoice();
        InvoiceData data = stored.data();
        if (original.status() != InvoiceStatus.AUTHORIZED || !original.type().name().startsWith("INVOICE_")) {
            throw new InvalidDataException("id", Message.of("note.onlyAuthorizedInvoices"));
        }
        BigDecimal total = data.amounts().total();
        // What is left of the invoice after the notes already on it
        BigDecimal owed = book.invoice(context.tenantId(), context.environment(), invoiceId)
                .map(com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow::owed)
                .orElse(total);
        if (kind == Kind.CREDIT && owed.signum() <= 0) {
            throw new InvalidDataException("id", Message.of("note.alreadyCancelled"));
        }
        boolean whole = kind == Kind.CREDIT && (amount == null || amount.compareTo(owed) == 0);
        if (!whole && (amount == null || amount.signum() <= 0 || amount.scale() > 2)) {
            throw new InvalidDataException("amount", Message.of("note.amount.invalid"));
        }
        if (kind == Kind.CREDIT && !whole && amount.compareTo(owed) > 0) {
            throw new InvalidDataException("amount", Message.of("note.amount.overTotal"));
        }

        // The whole-invoice credit note has a fixed key: once authorized, the invoice is cancelled for good
        String fullKey = IssueNoteUseCase.fullCreditKey(invoiceId);
        Optional<Invoice> previous = whole ? invoices.findByIdempotencyKey(context, fullKey) : Optional.empty();
        if (previous.isPresent() && previous.get().status() == InvoiceStatus.AUTHORIZED) {
            throw new InvalidDataException("id", Message.of("note.alreadyCancelled"));
        }
        String key = whole && previous.isEmpty() ? fullKey : idempotencyKey;

        LocalDate today = LocalDate.now(clock.withZone(ARGENTINA));
        VoucherKind type = noteType(original.type(), kind);
        long issuerCuit = credentials.cuitOf(context.tenantId(), stored.credentialId());
        ServicePeriod period = data.servicePeriod() == null ? null
                : new ServicePeriod(data.servicePeriod().from(), data.servicePeriod().until(),
                        data.servicePeriod().paymentDueDate().isBefore(today) ? today
                                : data.servicePeriod().paymentDueDate());
        // Cancelling an untouched invoice copies its amounts exactly; otherwise its rates are kept in proportion
        BigDecimal noteTotal = whole ? owed.setScale(2, RoundingMode.UNNECESSARY)
                : amount.setScale(2, RoundingMode.UNNECESSARY);
        Scaled scaled = whole && owed.compareTo(total) == 0 ? new Scaled(data.amounts(), data.vatBreakdown())
                : scale(data, noteTotal);
        InvoiceData note = new InvoiceData(data.pointOfSale(), type, data.concept(), today, data.receiver(),
                scaled.amounts(), scaled.vat(), period, data.currency(),
                List.of(new AssociatedVoucher(original.type(), original.pointOfSale(), original.number(), issuerCuit,
                        data.date())));

        PrintDetails details = stored.details();
        String line = description == null || description.isBlank()
                ? defaultDescription(kind, whole, original) : description.strip();
        if (line.length() > 300) {
            throw new InvalidDataException("description", Message.of("field.maxLength", 300));
        }
        PrintDetails noteDetails = new PrintDetails(
                details == null ? null : details.receiverName(),
                details == null ? null : details.receiverAddress(),
                emailCustomer && details != null ? details.receiverEmail() : null,
                List.of(new PrintDetails.LineItem(line, BigDecimal.ONE, noteTotal)),
                null);

        IssueResult result = issuer.issue(context, new IssueInvoiceCommand(key, note, noteDetails));
        if (whole && result.status() == InvoiceStatus.AUTHORIZED) {
            // A cancelled invoice is no longer owed
            collections.untrack(context.tenantId(), invoiceId);
        }
        return result;
    }

    /** invoice_c and credit → credit_note_c. */
    static VoucherKind noteType(VoucherKind invoice, Kind kind) {
        String letter = invoice.name().substring(invoice.name().length() - 1);
        return VoucherKind.valueOf((kind == Kind.CREDIT ? "CREDIT_NOTE_" : "DEBIT_NOTE_") + letter);
    }

    private static String defaultDescription(Kind kind, boolean whole, Invoice original) {
        String name = original.type().name();
        String voucher = String.format(Locale.ROOT, "Factura %c %05d-%08d", name.charAt(name.length() - 1),
                original.pointOfSale(), original.number());
        if (kind == Kind.DEBIT) {
            return "Ajuste sobre " + voucher;
        }
        return whole ? "Anulación de " + voucher : "Ajuste parcial de " + voucher;
    }

    record Scaled(Amounts amounts, List<VatLine> vat) {
    }

    /**
     * The invoice's amounts in proportion to a new total, keeping its VAT rates. Rounding is settled on the
     * largest VAT base (or the net of a type C) so the parts add up to the total exactly.
     */
    static Scaled scale(InvoiceData data, BigDecimal noteTotal) {
        Amounts original = data.amounts();
        if (!data.type().itemizesVat()) {
            return new Scaled(new Amounts(noteTotal, null, noteTotal, null, null, null), List.of());
        }
        BigDecimal factor = noteTotal.divide(original.total(), 12, RoundingMode.HALF_UP);
        BigDecimal untaxed = part(original.untaxed(), factor);
        BigDecimal exempt = part(original.exempt(), factor);
        List<VatLine> lines = new ArrayList<>();
        for (VatLine line : data.vatBreakdown()) {
            lines.add(new VatLine(line.rate(), part(line.taxableBase(), factor), part(line.amount(), factor)));
        }
        BigDecimal net = lines.stream().map(VatLine::taxableBase).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal vat = lines.stream().map(VatLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal difference = noteTotal.subtract(untaxed.add(exempt).add(net).add(vat));
        if (difference.signum() != 0) {
            if (lines.isEmpty()) {
                if (exempt.signum() > 0) {
                    exempt = exempt.add(difference);
                } else {
                    untaxed = untaxed.add(difference);
                }
            } else {
                VatLine largest = lines.stream().max(Comparator.comparing(VatLine::taxableBase)).orElseThrow();
                lines.set(lines.indexOf(largest),
                        new VatLine(largest.rate(), largest.taxableBase().add(difference), largest.amount()));
                net = net.add(difference);
            }
        }
        return new Scaled(new Amounts(noteTotal, untaxed, net, exempt, null, vat), lines);
    }

    private static BigDecimal part(BigDecimal value, BigDecimal factor) {
        return value.multiply(factor).setScale(2, RoundingMode.HALF_UP);
    }
}
