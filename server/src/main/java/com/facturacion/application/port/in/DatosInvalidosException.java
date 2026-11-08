package com.facturacion.application.port.in;

/** Un dato de entrada no es válido. El campo usa el nombre que ve el cliente, por ejemplo private_key. */
public class DatosInvalidosException extends RuntimeException {

    private final String campo;

    public DatosInvalidosException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String campo() {
        return campo;
    }
}
