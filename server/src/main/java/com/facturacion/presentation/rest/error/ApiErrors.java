package com.facturacion.presentation.rest.error;

import com.facturacion.presentation.rest.RequestIdFilter;
import com.facturacion.presentation.rest.v1.dto.InvoiceResponse;
import com.facturacion.presentation.rest.v1.dto.InvoiceResponse.AuthorityMessage;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Construye respuestas de error, tanto desde controladores como desde filtros de seguridad. */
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

    public ResponseEntity<ApiError.Envelope> respuesta(HttpServletRequest request, HttpStatus status,
            String tipo, String codigo, String mensaje, String param) {
        return respuesta(request, status, tipo, codigo, mensaje, param, null, null);
    }

    public ResponseEntity<ApiError.Envelope> respuesta(HttpServletRequest request, HttpStatus status, String tipo,
            String codigo, String mensaje, String param, List<AuthorityMessage> erroresAutoridad, InvoiceResponse factura) {
        ApiError error = new ApiError(tipo, codigo, mensaje, param, RequestIdFilter.de(request),
                erroresAutoridad == null || erroresAutoridad.isEmpty() ? null : erroresAutoridad, factura);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(new ApiError.Envelope(error));
    }

    /** Para filtros, que escriben la respuesta directamente sin pasar por Spring MVC. */
    public void escribir(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
            String tipo, String codigo, String mensaje) throws IOException {
        ApiError error = new ApiError(tipo, codigo, mensaje, null, RequestIdFilter.de(request), null, null);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getOutputStream(), new ApiError.Envelope(error));
    }
}
