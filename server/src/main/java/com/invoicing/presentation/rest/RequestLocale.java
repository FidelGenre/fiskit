package com.invoicing.presentation.rest;

import com.invoicing.domain.message.Messages;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.springframework.http.HttpHeaders;

/**
 * Language of a response's texts.
 * <ul>
 *   <li>Public API (/v1): always English, like most developer APIs. Integrations rely on the stable
 *       error code; the text is for whoever reads the logs.</li>
 *   <li>Internal API (/internal, used by the dashboard): the dashboard sends the language the person
 *       chose (Accept-Language), so its errors appear in the language of the screen.</li>
 * </ul>
 * The header is read directly (not request.getLocale()) so the server's own locale never decides it.
 */
public final class RequestLocale {

    private RequestLocale() {
    }

    public static Locale of(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!path.startsWith("/internal/")) {
            return Messages.DEFAULT;
        }
        return Messages.fromAcceptLanguage(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
    }
}
