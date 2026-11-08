package com.invoicing.domain.certificate;

/** Tax authority business web services for which an access ticket can be requested. */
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
