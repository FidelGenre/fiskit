package com.invoicing.domain.invoice;

import java.math.BigDecimal;
import java.util.List;

/**
 * What the printed voucher shows beyond the tax data: the tax authority does not receive it, so it never
 * changes the voucher. Everything is optional; blank texts are taken as missing.
 *
 * @param receiverName receiver's name or company name
 * @param receiverEmail where the voucher can be sent
 * @param items lines of the voucher; without them the PDF shows a single line with the total
 */
public record PrintDetails(
        String receiverName,
        String receiverAddress,
        String receiverEmail,
        List<LineItem> items,
        String notes) {

    public PrintDetails {
        receiverName = blankToNull(receiverName);
        receiverAddress = blankToNull(receiverAddress);
        receiverEmail = blankToNull(receiverEmail);
        notes = blankToNull(notes);
        items = items == null ? List.of() : List.copyOf(items);
    }

    public boolean blank() {
        return receiverName == null && receiverAddress == null && receiverEmail == null && items.isEmpty()
                && notes == null;
    }

    /**
     * @param unitPrice as the voucher shows it: with VAT for B and C, without VAT for A
     */
    public record LineItem(String description, BigDecimal quantity, BigDecimal unitPrice) {

        public LineItem {
            description = description == null ? "" : description.strip();
            quantity = quantity == null ? BigDecimal.ONE : quantity;
            unitPrice = unitPrice == null ? BigDecimal.ZERO : unitPrice;
        }

        public BigDecimal subtotal() {
            return quantity.multiply(unitPrice);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
