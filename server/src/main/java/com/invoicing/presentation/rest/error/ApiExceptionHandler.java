package com.invoicing.presentation.rest.error;

import com.invoicing.domain.message.Message;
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
import com.invoicing.application.port.in.QuotaExceededException;
import com.invoicing.application.port.in.BillingUnavailableException;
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
 * Translates exceptions into API errors with stable codes. No internal detail (SOAP, SQL, stack
 * traces) reaches the client: unexpected errors are logged with their Request-Id.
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
                e.text(), InvoiceApiMapper.apiField(e.field()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError.Envelope> validation(MethodArgumentNotValidException e, HttpServletRequest request) {
        FieldError field = e.getBindingResult().getFieldError();
        String param = field == null ? null : InvoiceApiMapper.toSnakeCase(field.getField());
        boolean missing = field != null && "NotNull".equals(field.getCode());
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST,
                missing ? "parameter_missing" : "parameter_invalid",
                Message.of(missing ? "request.field.missing" : "request.field.invalid", param), param);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError.Envelope> unreadableBody(HttpMessageNotReadableException e, HttpServletRequest request) {
        JacksonException jackson = cause(e, JacksonException.class);
        String param = jackson == null ? null : path(jackson);
        if (jackson instanceof UnrecognizedPropertyException) {
            return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_unknown",
                    Message.of("request.field.unknown", param), param);
        }
        if (param != null && !param.isEmpty()) {
            return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_invalid",
                    Message.of("request.field.badValue", param), param);
        }
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "invalid_json",
                Message.of("request.json.invalid"), null);
    }

    @ExceptionHandler(InvalidDataException.class)
    ResponseEntity<ApiError.Envelope> invalidData(InvalidDataException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_invalid",
                e.text(), e.field());
    }

    @ExceptionHandler({MissingServletRequestPartException.class, MissingServletRequestParameterException.class})
    ResponseEntity<ApiError.Envelope> missingParameter(Exception e, HttpServletRequest request) {
        String param = e instanceof MissingServletRequestPartException part
                ? part.getRequestPartName()
                : ((MissingServletRequestParameterException) e).getParameterName();
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_missing",
                Message.of("request.field.missing", param), param);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiError.Envelope> fileTooLarge(MaxUploadSizeExceededException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "file_too_large",
                Message.of("request.file.tooLarge"), null);
    }

    @ExceptionHandler(CredentialNotConfiguredException.class)
    ResponseEntity<ApiError.Envelope> missingCredential(CredentialNotConfiguredException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.BAD_REQUEST, AUTHORITY, "credentials_missing", e.text(), null);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    ResponseEntity<ApiError.Envelope> invalidCredentials(InvalidCredentialsException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.UNAUTHORIZED, AUTHENTICATION, "invalid_credentials",
                e.text(), null);
    }

    @ExceptionHandler(AccountLockedException.class)
    ResponseEntity<ApiError.Envelope> accountLocked(AccountLockedException e, HttpServletRequest request) {
        ResponseEntity<ApiError.Envelope> response = errors.response(request, HttpStatus.TOO_MANY_REQUESTS,
                AUTHENTICATION, "account_locked", e.text(), null);
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, e.remaining().toSeconds())))
                .body(response.getBody());
    }

    /** 402: the request is valid but the plan does not include more live invoices this month. */
    @ExceptionHandler(QuotaExceededException.class)
    ResponseEntity<ApiError.Envelope> quotaExceeded(QuotaExceededException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.PAYMENT_REQUIRED, INVALID_REQUEST,
                e.overdue() ? "overage_payment_overdue" : "monthly_quota_exceeded", e.text(), null);
    }

    @ExceptionHandler(BillingUnavailableException.class)
    ResponseEntity<ApiError.Envelope> billingUnavailable(BillingUnavailableException e, HttpServletRequest request) {
        if (e.getCause() != null) {
            log.error("Payment provider error in {} {} requestId={}", request.getMethod(), request.getRequestURI(),
                    request.getAttribute(RequestIdFilter.ATTRIBUTE), e.getCause());
        }
        return errors.response(request, HttpStatus.SERVICE_UNAVAILABLE, API, "billing_unavailable", e.text(), null);
    }

    @ExceptionHandler(RateLimitExceededException.class)
    ResponseEntity<ApiError.Envelope> limitExceeded(RateLimitExceededException e, HttpServletRequest request) {
        ResponseEntity<ApiError.Envelope> response = errors.response(request, HttpStatus.TOO_MANY_REQUESTS,
                RATE_LIMIT, "rate_limited", e.text(), null);
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, e.retryAfter().toSeconds())))
                .body(response.getBody());
    }

    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    ResponseEntity<ApiError.Envelope> emailRegistered(EmailAlreadyRegisteredException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.CONFLICT, INVALID_REQUEST, "email_taken", e.text(), "email");
    }

    @ExceptionHandler(InvalidTokenException.class)
    ResponseEntity<ApiError.Envelope> invalidToken(InvalidTokenException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "token_invalid", e.text(),
                "token");
    }

    @ExceptionHandler(EmailNotVerifiedException.class)
    ResponseEntity<ApiError.Envelope> emailNotVerified(EmailNotVerifiedException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.FORBIDDEN, INVALID_REQUEST, "email_not_verified",
                e.text(), null);
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    ResponseEntity<ApiError.Envelope> idempotency(IdempotencyConflictException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.CONFLICT, IDEMPOTENCY, "idempotency_key_reused",
                e.text(), "Idempotency-Key");
    }

    @ExceptionHandler({InvoiceNotFoundException.class, ResourceNotFoundException.class,
            MethodArgumentTypeMismatchException.class, NoResourceFoundException.class})
    ResponseEntity<ApiError.Envelope> noFound(Exception e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.NOT_FOUND, INVALID_REQUEST, "resource_missing",
                Message.of("request.notFound"), null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError.Envelope> method(HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.METHOD_NOT_ALLOWED, INVALID_REQUEST, "method_not_allowed",
                Message.of("request.method.notAllowed", e.getMethod()), null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiError.Envelope> mediaType(HttpMediaTypeNotSupportedException e, HttpServletRequest request) {
        return errors.response(request, HttpStatus.UNSUPPORTED_MEDIA_TYPE, INVALID_REQUEST,
                "unsupported_media_type", Message.of("request.mediaType"), null);
    }

    @ExceptionHandler(com.invoicing.application.port.in.TaxpayerLookupUnavailableException.class)
    ResponseEntity<ApiError.Envelope> taxpayerLookup(
            com.invoicing.application.port.in.TaxpayerLookupUnavailableException e, HttpServletRequest request) {
        log.warn("Taxpayer lookup unavailable requestId={}: {}", RequestIdFilter.of(request),
                e.getCause() == null ? "no platform credential" : e.getCause().getMessage());
        return withRetry(errors.response(request, HttpStatus.SERVICE_UNAVAILABLE, AUTHORITY,
                "taxpayer_lookup_unavailable", e.text(), null));
    }

    @ExceptionHandler(AuthorityAuthenticationException.class)
    ResponseEntity<ApiError.Envelope> wsaa(AuthorityAuthenticationException e, HttpServletRequest request) {
        return switch (e.reason()) {
            case INVALID_CREDENTIAL -> authorityNotRetryable(request, "certificate_invalid", e.text(), List.of());
            case SERVICE_NOT_AUTHORIZED -> authorityNotRetryable(request, "service_not_authorized",
                    Message.of("authority.serviceNotAuthorized"), List.of());
            case REQUEST_REJECTED -> authorityNotRetryable(request, "authority_auth_rejected", e.text(), List.of());
            case INVALID_RESPONSE -> errors.response(request, HttpStatus.BAD_GATEWAY, AUTHORITY, "authority_bad_response",
                    Message.of("authority.badResponse"), null);
            case AUTHORITY_UNAVAILABLE, TICKET_ALREADY_ISSUED -> authorityUnavailable(request,
                    Message.of("authority.authUnavailable"));
        };
    }

    @ExceptionHandler(AuthorityInvoicingException.class)
    ResponseEntity<ApiError.Envelope> wsfe(AuthorityInvoicingException e, HttpServletRequest request) {
        List<AuthorityMessage> fromAuthority = e.errors().stream().map(m -> new AuthorityMessage(m.code(), m.message())).toList();
        return switch (e.reason()) {
            case AUTHENTICATION_REJECTED -> authorityNotRetryable(request, "authority_auth_rejected", e.text(), fromAuthority);
            case REQUEST_REJECTED -> authorityNotRetryable(request, "authority_request_rejected", e.text(), fromAuthority);
            case INVALID_RESPONSE -> errors.response(request, HttpStatus.BAD_GATEWAY, AUTHORITY, "authority_bad_response",
                    Message.of("authority.badResponse"), null);
            case NUMBERING_BUSY -> withRetry(errors.response(request, HttpStatus.SERVICE_UNAVAILABLE, API,
                    "numbering_busy", e.text(), null));
            case AUTHORITY_UNAVAILABLE, UNCERTAIN_RESULT -> authorityUnavailable(request,
                    Message.of("authority.invoicingUnavailable"));
        };
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError.Envelope> unexpected(Exception e, HttpServletRequest request) {
        log.error("Unexpected error in {} {} requestId={}",
                request.getMethod(), request.getRequestURI(), RequestIdFilter.of(request), e);
        return errors.response(request, HttpStatus.INTERNAL_SERVER_ERROR, API, "internal_error",
                Message.of("internal.error"), null);
    }

    /** Tax authority errors the client must fix (certificate, authorization, data): 400. */
    private ResponseEntity<ApiError.Envelope> authorityNotRetryable(
            HttpServletRequest request, String code, Message message, List<AuthorityMessage> fromAuthority) {
        return errors.response(request, HttpStatus.BAD_REQUEST, AUTHORITY, code, message, null, fromAuthority, null);
    }

    /** Nothing was issued: the client can retry with the same Idempotency-Key. */
    private ResponseEntity<ApiError.Envelope> authorityUnavailable(HttpServletRequest request, Message message) {
        return withRetry(errors.response(request, HttpStatus.SERVICE_UNAVAILABLE, AUTHORITY, "authority_unavailable",
                message, null));
    }

    private static ResponseEntity<ApiError.Envelope> withRetry(ResponseEntity<ApiError.Envelope> response) {
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, RETRY_IN_SECONDS)
                .body(response.getBody());
    }

    /** Field path in JSON notation, for example receiver.document_type or vat_breakdown[0].rate. */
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
