package com.invoicing.application.port.out;

import com.invoicing.domain.message.LocalizedException;
import com.invoicing.domain.message.Message;
import com.invoicing.domain.certificate.Environment;

/** The tenant has not uploaded an active certificate for the request's environment. */
public class CredentialNotConfiguredException extends LocalizedException {

    private final Environment environment;

    public CredentialNotConfiguredException(Environment environment) {
        super(Message.of("credential.notConfigured", Message.of(environment == Environment.LIVE ? "environment.live" : "environment.test")));
        this.environment = environment;
    }

    public Environment environment() {
        return environment;
    }
}
