package com.invoicing.application.port.out;

/**
 * Ya existe un usuario con ese email.
 *
 * <p>A user with that email already exists.
 */
public class EmailAlreadyRegisteredException extends RuntimeException {

    public EmailAlreadyRegisteredException() {
        super("Ya existe una cuenta con ese email");
    }
}
