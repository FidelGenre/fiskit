package com.invoicing.presentation.rest.error;

import com.invoicing.domain.message.Message;
import com.invoicing.presentation.rest.RequestIdFilter;
import com.invoicing.presentation.rest.RequestLocale;
import com.invoicing.presentation.rest.v1.dto.InvoiceResponse;
import com.invoicing.presentation.rest.v1.dto.InvoiceResponse.AuthorityMessage;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Builds error responses, from both controllers and security filters. */
@Component
public class ApiErrors {

    public static final String INVALID_REQUEST = "invalid_request_error";
    public static final String AUTHENTICATION = "authentication_error";
    public static final String IDEMPOTENCY = "idempotency_error";
    public static final String AUTHORITY = "authority_error";
    public static final String API = "api_error";
    public static final String RATE_LIMIT = "rate_limit_error";

    private final JsonMapper json;

    public ApiErrors(JsonMapper json) {
        this.json = json;
    }

    public ResponseEntity<ApiError.Envelope> response(HttpServletRequest request, HttpStatus status,
            String type, String code, Message message, String param) {
        return response(request, status, type, code, message, param, null, null);
    }

    public ResponseEntity<ApiError.Envelope> response(HttpServletRequest request, HttpStatus status, String type,
            String code, Message message, String param, List<AuthorityMessage> authorityErrors, InvoiceResponse invoice) {
        Locale locale = RequestLocale.of(request);
        ApiError error = new ApiError(type, code, message.in(locale), param, RequestIdFilter.of(request),
                authorityErrors == null || authorityErrors.isEmpty() ? null : authorityErrors, invoice);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_LANGUAGE, locale.toLanguageTag())
                .body(new ApiError.Envelope(error));
    }

    /** For filters, which write the response directly without going through Spring MVC. */
    public void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
            String type, String code, Message message) throws IOException {
        Locale locale = RequestLocale.of(request);
        ApiError error = new ApiError(type, code, message.in(locale), null, RequestIdFilter.of(request), null, null);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CONTENT_LANGUAGE, locale.toLanguageTag());
        json.writeValue(response.getOutputStream(), new ApiError.Envelope(error));
    }
}
