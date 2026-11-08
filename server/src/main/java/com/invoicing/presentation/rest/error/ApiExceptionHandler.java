package com.invoicing.presentation.rest.error;

import static com.invoicing.presentation.rest.error.ApiErrors.AUTHORITY;
import static com.invoicing.presentation.rest.error.ApiErrors.API;
import static com.invoicing.presentation.rest.error.ApiErrors.AUTHENTICATION;
import static com.invoicing.presentation.rest.error.ApiErrors.IDEMPOTENCY;
import static com.invoicing.presentation.rest.error.ApiErrors.INVALID_REQUEST;
import static com.invoicing.presentation.rest.error.ApiErrors.RATE_LIMIT;

import com.invoicing.application.port.in.InvalidCredentialsException;
import com.invoicing.application.port.in.AccountLockedException;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.EmailNotVerifiedException;
import com.invoicing.application.port.in.InvalidTokenException;
import com.invoicing.application.port.in.InvoiceNotFoundException;
import com.invoicing.application.port.in.RateLimitExceededException;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.port.out.AuthorityAuthenticationException;
import com.invoicing.application.port.out.CredentialNotConfiguredException;
import com.invoicing.application.port.out.EmailAlreadyRegisteredException;
import com.invoicing.application.port.out.AuthorityInvoicingException;
import com.invoicing.application.port.out.IdempotencyConflictException;
import com.invoicing.domain.invoice.InvalidInvoiceException;
import com.invoicing.presentation.rest.RequestIdFilter;
import com.invoicing.presentation.rest.v1.dto.InvoiceResponse.AuthorityMessage;
import com.invoicing.presentation.rest.v1.mapper.InvoiceApiMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

/**
 * Traduce excepciones a errores de la API con códigos estables. Ningún detalle interno (SOAP, SQL,
 * stack traces) llega al cliente: los errores inesperados se registran con su Request-Id.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private static final String RETRY_IN_SECONDS = "10";

    private final ApiErrors errors;

    public ApiExceptionHandler(ApiErrors errors) {
        this.errors = errors;
    }

    @ExceptionHandler(InvalidInvoiceException.class)
    ResponseEntity<ApiError.Envelope> invalidInvoice(InvalidInvoiceException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_invalid",
                e.getMessage(), InvoiceApiMapper.apiField(e.field()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError.Envelope> validation(MethodArgumentNotValidException e, HttpServletRequest request) {
        FieldError field = e.getBindingResult().getFieldError();
        String param = field == null ? null : InvoiceApiMapper.toSnakeCase(field.getField());
        boolean missing = field != null && "NotNull".equals(field.getCode());
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST,
                missing ? "parameter_missing" : "parameter_invalid",
                missing ? "Falta el campo obligatorio " + param : "El campo " + param + " no es válido", param);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError.Envelope> unreadableBody(HttpMessageNotReadableException e, HttpServletRequest request) {
        JacksonException jackson = cause(e, JacksonException.class);
        String param = jackson == null ? null : path(jackson);
        if (jackson instanceof UnrecognizedPropertyException) {
            return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_unknown",
                    "El campo " + param + " no existe", param);
        }
        if (param != null && !param.isEmpty()) {
            return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_invalid",
                    "El campo " + param + " tiene un valor o tipo inválido", param);
        }
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "invalid_json",
                "El cuerpo de la petición no es un JSON válido", null);
    }

    @ExceptionHandler(InvalidDataException.class)
    ResponseEntity<ApiError.Envelope> invalidData(InvalidDataException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_invalid",
                e.getMessage(), e.field());
    }

    @ExceptionHandler({MissingServletRequestPartException.class, MissingServletRequestParameterException.class})
    ResponseEntity<ApiError.Envelope> missingParameter(Exception e, HttpServletRequest request) {
        String param = e instanceof MissingServletRequestPartException part
                ? part.getRequestPartName()
                : ((MissingServletRequestParameterException) e).getParameterName();
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_missing",
                "Falta el campo obligatorio " + param, param);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiError.Envelope> fileTooLarge(MaxUploadSizeExceededException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "file_too_large",
                "Cada archivo admite hasta 64 KB", null);
    }

    @ExceptionHandler(CredentialNotConfiguredException.class)
    ResponseEntity<ApiError.Envelope> missingCredential(CredentialNotConfiguredException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.BAD_REQUEST, AUTHORITY, "credentials_missing", e.getMessage(), null);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    ResponseEntity<ApiError.Envelope> invalidCredentials(InvalidCredentialsException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.UNAUTHORIZED, AUTHENTICATION, "invalid_credentials",
                e.getMessage(), null);
    }

    @ExceptionHandler(AccountLockedException.class)
    ResponseEntity<ApiError.Envelope> accountLocked(AccountLockedException e, HttpServletRequest request) {
        ResponseEntity<ApiError.Envelope> response = errors.response(request, HttpStatus.TOO_MANY_REQUESTS,
                AUTHENTICATION, "account_locked", e.getMessage(), null);
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, e.remaining().toSeconds())))
                .body(response.getBody());
    }

    @ExceptionHandler(RateLimitExceededException.class)
    ResponseEntity<ApiError.Envelope> limitExceeded(RateLimitExceededException e, HttpServletRequest request) {
        ResponseEntity<ApiError.Envelope> response = errors.response(request, HttpStatus.TOO_MANY_REQUESTS,
                RATE_LIMIT, "rate_limited", e.getMessage(), null);
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, e.retryAfter().toSeconds())))
                .body(response.getBody());
    }

    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    ResponseEntity<ApiError.Envelope> emailRegistered(EmailAlreadyRegisteredException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.CONFLICT, INVALID_REQUEST, "email_taken", e.getMessage(), "email");
    }

    @ExceptionHandler(InvalidTokenException.class)
    ResponseEntity<ApiError.Envelope> invalidToken(InvalidTokenException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "token_invalid", e.getMessage(),
                "token");
    }

    @ExceptionHandler(EmailNotVerifiedException.class)
    ResponseEntity<ApiError.Envelope> emailNotVerified(EmailNotVerifiedException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.FORBIDDEN, INVALID_REQUEST, "email_not_verified",
                e.getMessage(), null);
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    ResponseEntity<ApiError.Envelope> idempotency(IdempotencyConflictException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.CONFLICT, IDEMPOTENCY, "idempotency_key_reused",
                e.getMessage(), "Idempotency-Key");
    }

    @ExceptionHandler({InvoiceNotFoundException.class, ResourceNotFoundException.class,
            MethodArgumentTypeMismatchException.class, NoResourceFoundException.class})
    ResponseEntity<ApiError.Envelope> noFound(Exception e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.NOT_FOUND, INVALID_REQUEST, "resource_missing",
                "El recurso solicitado no existe", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError.Envelope> method(HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.METHOD_NOT_ALLOWED, INVALID_REQUEST, "method_not_allowed",
                "Método " + e.getMethod() + " no permitido en esta ruta", null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiError.Envelope> mediaType(HttpMediaTypeNotSupportedException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.UNSUPPORTED_MEDIA_TYPE, INVALID_REQUEST,
                "unsupported_media_type", "El cuerpo debe enviarse como application/json", null);
    }

    @ExceptionHandler(AuthorityAuthenticationException.class)
    ResponseEntity<ApiError.Envelope> wsaa(AuthorityAuthenticationException e, HttpServletRequest request) {
        return switch (e.reason()) {
            case INVALID_CREDENTIAL -> authorityNotRetryable(request, "certificate_invalid", e.getMessage(), List.of());
            case SERVICE_NOT_AUTHORIZED -> authorityNotRetryable(request, "service_not_authorized",
                    "El certificado no tiene autorizado el servicio de facturación electrónica en la autoridad fiscal", List.of());
            case REQUEST_REJECTED -> authorityNotRetryable(request, "authority_auth_rejected", e.getMessage(), List.of());
            case INVALID_RESPONSE -> errors.response(request, HttpStatus.BAD_GATEWAY, AUTHORITY, "authority_bad_response",
                    "La autoridad fiscal devolvió una respuesta que no se pudo interpretar", null);
            case AUTHORITY_UNAVAILABLE, TICKET_ALREADY_ISSUED -> authorityUnavailable(request,
                    "La autenticación con la autoridad fiscal no está disponible en este momento");
        };
    }

    @ExceptionHandler(AuthorityInvoicingException.class)
    ResponseEntity<ApiError.Envelope> wsfe(AuthorityInvoicingException e, HttpServletRequest request) {
        List<AuthorityMessage> fromAuthority = e.errors().stream().map(m -> new AuthorityMessage(m.code(), m.message())).toList();
        return switch (e.reason()) {
            case AUTHENTICATION_REJECTED -> authorityNotRetryable(request, "authority_auth_rejected", e.getMessage(), fromAuthority);
            case REQUEST_REJECTED -> authorityNotRetryable(request, "authority_request_rejected", e.getMessage(), fromAuthority);
            case INVALID_RESPONSE -> errors.response(request, HttpStatus.BAD_GATEWAY, AUTHORITY, "authority_bad_response",
                    "La autoridad fiscal devolvió una respuesta que no se pudo interpretar", null);
            case NUMBERING_BUSY -> withRetry(errors.response(request, HttpStatus.SERVICE_UNAVAILABLE, API,
                    "numbering_busy", e.getMessage(), null));
            case AUTHORITY_UNAVAILABLE, UNCERTAIN_RESULT -> authorityUnavailable(request,
                    "La facturación de la autoridad fiscal no está disponible en este momento");
        };
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError.Envelope> unexpected(Exception e, HttpServletRequest request) {
        log.error("Error inesperado en {} {} requestId={}",
                request.getMethod(), request.getRequestURI(), RequestIdFilter.of(request), e);
        return errors.response(request, HttpStatus.INTERNAL_SERVER_ERROR, API, "internal_error",
                "Error interno. Informá el Request-Id a soporte.", null);
    }

    /** Errores de la autoridad fiscal que el cliente debe corregir (certificado, autorización, datos): 400. */
    private ResponseEntity<ApiError.Envelope> authorityNotRetryable(
            HttpServletRequest request, String code, String message, List<AuthorityMessage> fromAuthority) {
        return errors.response(request, HttpStatus.BAD_REQUEST, AUTHORITY, code, message, null, fromAuthority, null);
    }

    /** Nada se emitió: el cliente puede reintentar con la misma Idempotency-Key. */
    private ResponseEntity<ApiError.Envelope> authorityUnavailable(HttpServletRequest request, String message) {
        return withRetry(errors.response(request, HttpStatus.SERVICE_UNAVAILABLE, AUTHORITY, "authority_unavailable",
                message + ". Reintentá con la misma Idempotency-Key.", null));
    }

    private static ResponseEntity<ApiError.Envelope> withRetry(ResponseEntity<ApiError.Envelope> response) {
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, RETRY_IN_SECONDS)
                .body(response.getBody());
    }

    /** Ruta del campo en notación JSON, por ejemplo receiver.document_type o vat_breakdown[0].rate. */
    private static String path(JacksonException e) {
        StringBuilder path = new StringBuilder();
        for (JacksonException.Reference reference : e.getPath()) {
            if (reference.getPropertyName() != null) {
                path.append(path.isEmpty() ? "" : ".").append(reference.getPropertyName());
            } else if (reference.getIndex() >= 0) {
                path.append('[').append(reference.getIndex()).append(']');
            }
        }
        return path.toString();
    }

    private static <T extends Throwable> T cause(Throwable e, Class<T> type) {
        for (Throwable current = e; current != null; current = current.getCause()) {
            if (type.isInstance(current)) {
                return type.cast(current);
            }
        }
        return null;
    }
}
