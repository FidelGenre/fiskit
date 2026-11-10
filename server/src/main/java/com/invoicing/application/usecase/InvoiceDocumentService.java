package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceDocumentUseCase;
import com.invoicing.application.port.in.InvoiceNotFoundException;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.InvoicePdfPort;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import com.invoicing.application.port.out.IssuerProfileRepository;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.IssuerProfile;
import com.invoicing.domain.invoice.PrintableInvoice;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.domain.message.Message;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

public class InvoiceDocumentService implements InvoiceDocumentUseCase {

    private final InvoiceRepository invoices;
    private final CredentialPort credentials;
    private final IssuerProfileRepository profiles;
    private final InvoicePdfPort pdf;

    public InvoiceDocumentService(InvoiceRepository invoices, CredentialPort credentials,
            IssuerProfileRepository profiles, InvoicePdfPort pdf) {
        this.invoices = invoices;
        this.credentials = credentials;
        this.profiles = profiles;
        this.pdf = pdf;
    }

    @Override
    public Document pdf(TenantContext context, UUID invoiceId) {
        StoredInvoice stored = invoices.findStored(context, invoiceId)
                .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        Invoice invoice = stored.invoice();
        if (invoice.status() != InvoiceStatus.AUTHORIZED) {
            throw new InvalidDataException("id", Message.of("invoice.pdf.notAuthorized", invoice.status()));
        }
        long cuit = credentials.cuitOf(context.tenantId(), stored.credentialId());
        PrintableInvoice printable = new PrintableInvoice(context.environment(), cuit,
                profiles.find(context.tenantId()).orElse(null), invoice, stored.data(), stored.details());
        return new Document(fileName(invoice), pdf.render(printable));
    }

    @Override
    public Optional<IssuerProfile> profile(UUID tenantId) {
        return profiles.find(tenantId);
    }

    @Override
    public IssuerProfile saveProfile(UUID tenantId, IssuerProfile profile) {
        IssuerProfile clean = new IssuerProfile(
                required("legal_name", profile.legalName(), 200),
                optional("trade_name", profile.tradeName(), 200),
                required("address", profile.address(), 300),
                profile.vatCondition(),
                optional("gross_income", profile.grossIncome(), 50),
                profile.activityStart());
        if (clean.vatCondition() == null) {
            throw new InvalidDataException("vat_condition", Message.of("field.required", "vat_condition"));
        }
        profiles.save(tenantId, clean);
        return clean;
    }

    /** For example factura-c-0001-00000042.pdf. */
    static String fileName(Invoice invoice) {
        return String.format(Locale.ROOT, "%s-%c-%04d-%08d.pdf", kindName(invoice.type()),
                Character.toLowerCase(invoice.type().name().charAt(invoice.type().name().length() - 1)),
                invoice.pointOfSale(), invoice.number());
    }

    private static String kindName(VoucherKind type) {
        String name = type.name();
        if (name.startsWith("CREDIT_NOTE")) {
            return "nota-de-credito";
        }
        if (name.startsWith("DEBIT_NOTE")) {
            return "nota-de-debito";
        }
        return "factura";
    }

    private static String required(String field, String value, int max) {
        String clean = optional(field, value, max);
        if (clean == null) {
            throw new InvalidDataException(field, Message.of("field.required", field));
        }
        return clean;
    }

    private static String optional(String field, String value, int max) {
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
