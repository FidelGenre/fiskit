package com.facturacion.application.port.out;

/**
 * Ya existe un usuario con ese email.
 *
 * <p>A user with that email already exists.
 */
public class EmailYaRegistradoException extends RuntimeException {

    public EmailYaRegistradoException() {
        super("Ya existe una cuenta con ese email");
    }
}
