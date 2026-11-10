package com.invoicing.application.port.in;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;

/** The tax authority's registry cannot be queried now: it is down, or the platform is not authorized. */
public class TaxpayerLookupUnavailableException extends LocalizedException {

    public TaxpayerLookupUnavailableException(Throwable cause) {
        super(Message.of("taxpayer.unavailable"), cause);
    }
}
