package com.invoicing.domain.invoice;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Estado persistido de una factura.
 *
 * @param numero asignado mientras se procesa o al autorizarse; null en otro caso
 */
public record Invoice(
        UUID id,
        InvoiceStatus status,
        int pointOfSale,
        VoucherKind type,
        Long number,
        String cae,
        LocalDate caeDueDate,
        List<AuthorityMessage> observations,
        List<AuthorityMessage> errors) {

    public Invoice {
        observations = observations == null ? List.of() : List.copyOf(observations);
        errors = errors == null ? List.of() : List.copyOf(errors);
    }
}
