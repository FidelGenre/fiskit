package com.facturacion.domain.certificado;

/** Web services de negocio de la autoridad fiscal para los que se puede pedir un ticket de acceso. */
public enum ServicioAutoridad {
    WSFE("wsfe");

    private final String codigo;

    ServicioAutoridad(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }
}
