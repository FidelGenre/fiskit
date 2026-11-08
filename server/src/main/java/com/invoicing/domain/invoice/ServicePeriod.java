package com.invoicing.domain.invoice;

import java.time.LocalDate;

/** Required dates when the concept includes services. */
public record ServicePeriod(LocalDate from, LocalDate until, LocalDate paymentDueDate) {

    public ServicePeriod {
        if (from == null || until == null || paymentDueDate == null) {
            throw new InvalidInvoiceException("servicePeriod",
                    "Desde, hasta y vencimiento de pago son obligatorios para servicios");
        }
        if (until.isBefore(from)) {
            throw new InvalidInvoiceException("servicePeriod.until", "El período termina antes de empezar");
        }
    }
}
