package com.invoicing.domain.invoice;

import java.time.LocalDate;

/**
 * Comprobante al que refiere una nota de crédito o débito.
 *
 * @param cuitEmisor opcional
 * @param fecha opcional
 */
public record AssociatedVoucher(
        VoucherKind type, int pointOfSale, long number, Long issuerCuit, LocalDate date) {

    public AssociatedVoucher {
        if (type == null) {
            throw new InvalidInvoiceException("associatedVouchers.type", "El tipo es obligatorio");
        }
        if (pointOfSale < 1 || pointOfSale > 99_999) {
            throw new InvalidInvoiceException("associatedVouchers.pointOfSale", "El punto de venta no es válido");
        }
        if (number < 1) {
            throw new InvalidInvoiceException("associatedVouchers.number", "El número no es válido");
        }
        if (issuerCuit != null && !Cuit.isValid(issuerCuit)) {
            throw new InvalidInvoiceException("associatedVouchers.issuerCuit", "El CUIT no es válido");
        }
    }
}
