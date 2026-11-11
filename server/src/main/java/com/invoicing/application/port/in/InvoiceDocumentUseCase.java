package com.invoicing.application.port.in;

import com.invoicing.application.command.TenantContext;
import com.invoicing.domain.invoice.IssuerProfile;
import java.util.Optional;
import java.util.UUID;

/** The printed voucher (PDF with the tax authority's QR code) and the issuer's data it shows. */
public interface InvoiceDocumentUseCase {

    /**
     * The voucher as a PDF, ready to hand to the customer.
     *
     * @throws InvoiceNotFoundException if it does not exist in the request's environment
     * @throws InvalidDataException if it is not authorized: only vouchers with CAE are printed
     */
    Document pdf(TenantContext context, UUID invoiceId);

    /**
     * Emails the voucher PDF to the customer, from the platform with replies to the company.
     *
     * @param recipient null to use the email the invoice was issued with
     * @return the address it was sent to
     * @throws InvalidDataException if there is no valid address, or the invoice already had too many emails
     */
    String email(TenantContext context, UUID invoiceId, String recipient);

    Optional<IssuerProfile> profile(UUID tenantId);

    /** The company's email notices for live invoices: copies and failure alerts. */
    com.invoicing.application.port.out.NotificationSettingsRepository.Settings notifications(UUID tenantId);

    /** @throws InvalidDataException if the copy email is not valid */
    com.invoicing.application.port.out.NotificationSettingsRepository.Settings saveNotifications(UUID tenantId, com.invoicing.application.port.out.NotificationSettingsRepository.Settings settings);

    /** @throws InvalidDataException if a required field is missing or too long */
    IssuerProfile saveProfile(UUID tenantId, IssuerProfile profile);

    /** @param fileName for example factura-c-0001-00000042.pdf */
    record Document(String fileName, byte[] content) {
    }
}
