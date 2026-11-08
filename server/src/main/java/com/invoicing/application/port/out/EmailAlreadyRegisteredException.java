package com.invoicing.application.port.out;

/** A user with that email already exists. */
public class EmailAlreadyRegisteredException extends RuntimeException {

    public EmailAlreadyRegisteredException() {
        super("Ya existe una cuenta con ese email");
    }
}
