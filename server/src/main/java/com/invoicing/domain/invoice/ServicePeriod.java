package com.invoicing.domain.invoice;

import java.time.LocalDate;

/** Fechas obligatorias cuando el concepto incluye servicios. */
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
