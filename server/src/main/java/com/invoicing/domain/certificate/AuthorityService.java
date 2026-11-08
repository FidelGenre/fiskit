package com.invoicing.domain.certificate;

/** Web services de negocio de la autoridad fiscal para los que se puede pedir un ticket de acceso. */
public enum AuthorityService {
    WSFE("wsfe");

    private final String code;

    AuthorityService(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
