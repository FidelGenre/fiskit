package com.invoicing.presentation.rest;

import com.invoicing.domain.message.Messages;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.springframework.http.HttpHeaders;

/**
 * Language of the response, from the Accept-Language header: Spanish or English, English by default.
 * The header is read directly (not request.getLocale()) so the server's own locale never decides it.
 */
public final class RequestLocale {

    private RequestLocale() {
    }

    public static Locale of(HttpServletRequest request) {
        return Messages.fromAcceptLanguage(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
    }
}
