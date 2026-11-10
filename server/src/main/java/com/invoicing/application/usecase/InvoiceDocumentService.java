package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceDocumentUseCase;
import com.invoicing.application.port.in.InvoiceNotFoundException;
import com.invoicing.application.port.out.CredentialPort;
import com.invoicing.application.port.out.EmailOutboxPort;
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

public class InvoiceDocumentService implements InvoiceDocumentUseCase, AuthorizedInvoiceListener {

    /** Emails per invoice, so the feature cannot be used to send spam from the platform. */
    static final int MAX_EMAILS_PER_INVOICE = 5;
    private static final java.util.regex.Pattern EMAIL = java.util.regex.Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final InvoiceRepository invoices;
    private final EmailOutboxPort outbox;
    private final EmailTemplates templates;
    private final CredentialPort credentials;
    private final IssuerProfileRepository profiles;
    private final InvoicePdfPort pdf;

    public InvoiceDocumentService(InvoiceRepository invoices, CredentialPort credentials,
            IssuerProfileRepository profiles, InvoicePdfPort pdf, EmailOutboxPort outbox, EmailTemplates templates) {
        this.outbox = outbox;
        this.templates = templates;
        this.invoices = invoices;
        this.credentials = credentials;
        this.profiles = profiles;
        this.pdf = pdf;
    }

    @Override
    public Document pdf(TenantContext context, UUID invoiceId) {
        StoredInvoice stored = authorizedInvoice(context, invoiceId);
        return new Document(fileName(stored.invoice()), render(context, stored, profiles.find(context.tenantId())));
    }

    @Override
    public String email(TenantContext context, UUID invoiceId, String recipient) {
        StoredInvoice stored = authorizedInvoice(context, invoiceId);
        String to = recipient != null && !recipient.isBlank() ? recipient.strip()
                : stored.details() == null ? null : stored.details().receiverEmail();
        if (to == null) {
            throw new InvalidDataException("email", Message.of("field.required", "email"));
        }
        if (to.length() > 254 || !EMAIL.matcher(to).matches()) {
            throw new InvalidDataException("email", Message.of("invoice.email.invalid"));
        }
        if (invoices.emailsSent(context.tenantId(), invoiceId) >= MAX_EMAILS_PER_INVOICE) {
            throw new InvalidDataException("email", Message.of("invoice.email.limit", MAX_EMAILS_PER_INVOICE));
        }
        Optional<IssuerProfile> profile = profiles.find(context.tenantId());
        Invoice invoice = stored.invoice();
        long cuit = credentials.cuitOf(context.tenantId(), stored.credentialId());
        String issuer = profile.map(p -> p.tradeName() != null ? p.tradeName() : p.legalName())
                .orElse("CUIT " + cuit);
        String voucher = voucherTitle(invoice);
        String total = money(stored.data().amounts().total(), stored.data().currency().code());
        outbox.enqueue(templates.customerInvoice(to, issuer,
                stored.details() == null ? null : stored.details().receiverName(), voucher, total, invoice.cae(),
                new EmailOutboxPort.Attachment(fileName(invoice), render(context, stored, profile)),
                profiles.contactEmail(context.tenantId()).orElse(null)));
        invoices.recordEmail(context.tenantId(), invoiceId, to);
        return to;
    }

    /** Sends the voucher to the customer if the invoice was issued with its email. Never fails the issue. */
    @Override
    public void authorized(TenantContext context, UUID invoiceId) {
        try {
            StoredInvoice stored = invoices.findStored(context, invoiceId).orElse(null);
            if (stored != null && stored.details() != null && stored.details().receiverEmail() != null
                    && invoices.emailsSent(context.tenantId(), invoiceId) == 0) {
                email(context, invoiceId, null);
            }
        } catch (RuntimeException e) {
            // The invoice is already authorized; the email can still be sent from the dashboard or the API
        }
    }

    private StoredInvoice authorizedInvoice(TenantContext context, UUID invoiceId) {
        StoredInvoice stored = invoices.findStored(context, invoiceId)
                .orElseThrow(() -> new InvoiceNotFoundException(invoiceId));
        if (stored.invoice().status() != InvoiceStatus.AUTHORIZED) {
            throw new InvalidDataException("id", Message.of("invoice.pdf.notAuthorized", stored.invoice().status()));
        }
        return stored;
    }

    private byte[] render(TenantContext context, StoredInvoice stored, Optional<IssuerProfile> profile) {
        long cuit = credentials.cuitOf(context.tenantId(), stored.credentialId());
        return pdf.render(new PrintableInvoice(context.environment(), cuit, profile.orElse(null), stored.invoice(),
                stored.data(), stored.details()));
    }

    /** For example Factura C 00001-00000042. */
    static String voucherTitle(Invoice invoice) {
        String kind = switch (kindName(invoice.type())) {
            case "nota-de-credito" -> "Nota de crédito";
            case "nota-de-debito" -> "Nota de débito";
            default -> "Factura";
        };
        String name = invoice.type().name();
        return String.format(Locale.ROOT, "%s %c %05d-%08d", kind, name.charAt(name.length() - 1),
                invoice.pointOfSale(), invoice.number());
    }

    /** Argentine format: $ 1.234,56. */
    static String money(java.math.BigDecimal amount, String currency) {
        java.text.DecimalFormatSymbols symbols = new java.text.DecimalFormatSymbols(Locale.ROOT);
        symbols.setDecimalSeparator(',');
        symbols.setGroupingSeparator('.');
        String value = new java.text.DecimalFormat("#,##0.00", symbols).format(amount);
        return ("PES".equals(currency) ? "$ " : currency + " ") + value;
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
