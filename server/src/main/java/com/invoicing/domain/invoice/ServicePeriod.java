package com.invoicing.domain.invoice;

import com.invoicing.domain.message.Message;
import java.time.LocalDate;

/** Required dates when the concept includes services. */
public record ServicePeriod(LocalDate from, LocalDate until, LocalDate paymentDueDate) {

    public ServicePeriod {
        if (from == null || until == null || paymentDueDate == null) {
            throw new InvalidInvoiceException("servicePeriod",
                    Message.of("servicePeriod.dates.required"));
        }
        if (until.isBefore(from)) {
            throw new InvalidInvoiceException("servicePeriod.until", Message.of("servicePeriod.order"));
        }
    }
}
