package com.invoicing.domain.invoice;

import com.invoicing.domain.message.Message;
import java.time.LocalDate;

/**
 * Voucher referenced by a credit or debit note.
 *
 * @param issuerCuit optional
 * @param date optional
 */
public record AssociatedVoucher(
        VoucherKind type, int pointOfSale, long number, Long issuerCuit, LocalDate date) {

    public AssociatedVoucher {
        if (type == null) {
            throw new InvalidInvoiceException("associatedVouchers.type", Message.of("invoice.associated.type.required"));
        }
        if (pointOfSale < 1 || pointOfSale > 99_999) {
            throw new InvalidInvoiceException("associatedVouchers.pointOfSale", Message.of("invoice.associated.pointOfSale.invalid"));
        }
        if (number < 1) {
            throw new InvalidInvoiceException("associatedVouchers.number", Message.of("invoice.associated.number.invalid"));
        }
        if (issuerCuit != null && !Cuit.isValid(issuerCuit)) {
            throw new InvalidInvoiceException("associatedVouchers.issuerCuit", Message.of("cuit.invalid"));
        }
    }
}
