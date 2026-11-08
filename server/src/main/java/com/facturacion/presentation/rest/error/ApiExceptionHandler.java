package com.facturacion.presentation.rest.error;

import static com.facturacion.presentation.rest.error.ApiErrors.AUTHORITY;
import static com.facturacion.presentation.rest.error.ApiErrors.API;
import static com.facturacion.presentation.rest.error.ApiErrors.AUTHENTICATION;
import static com.facturacion.presentation.rest.error.ApiErrors.IDEMPOTENCY;
import static com.facturacion.presentation.rest.error.ApiErrors.INVALID_REQUEST;
import static com.facturacion.presentation.rest.error.ApiErrors.RATE_LIMIT;

import com.facturacion.application.port.in.CredencialesInvalidasException;
import com.facturacion.application.port.in.CuentaBloqueadaException;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.EmailNoVerificadoException;
import com.facturacion.application.port.in.TokenInvalidoException;
import com.facturacion.application.port.in.FacturaNoEncontradaException;
import com.facturacion.application.port.in.LimiteExcedidoException;
import com.facturacion.application.port.in.RecursoNoEncontradoException;
import com.facturacion.application.port.out.AutenticacionAutoridadException;
import com.facturacion.application.port.out.CredencialNoConfiguradaException;
import com.facturacion.application.port.out.EmailYaRegistradoException;
import com.facturacion.application.port.out.FacturacionAutoridadException;
import com.facturacion.application.port.out.IdempotenciaConflictoException;
import com.facturacion.domain.factura.FacturaInvalidaException;
import com.facturacion.presentation.rest.RequestIdFilter;
import com.facturacion.presentation.rest.v1.dto.InvoiceResponse.AuthorityMessage;
import com.facturacion.presentation.rest.v1.mapper.InvoiceApiMapper;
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
    private static final String REINTENTAR_EN_SEGUNDOS = "10";

    private final ApiErrors errores;

    public ApiExceptionHandler(ApiErrors errores) {
        this.errores = errores;
    }

    @ExceptionHandler(FacturaInvalidaException.class)
    ResponseEntity<ApiError.Envelope> facturaInvalida(FacturaInvalidaException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_invalid",
                e.getMessage(), InvoiceApiMapper.campoApi(e.campo()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError.Envelope> validacion(MethodArgumentNotValidException e, HttpServletRequest request) {
        FieldError campo = e.getBindingResult().getFieldError();
        String param = campo == null ? null : InvoiceApiMapper.aSnakeCase(campo.getField());
        boolean falta = campo != null && "NotNull".equals(campo.getCode());
        return errores.respuesta(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST,
                falta ? "parameter_missing" : "parameter_invalid",
                falta ? "Falta el campo obligatorio " + param : "El campo " + param + " no es válido", param);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError.Envelope> cuerpoIlegible(HttpMessageNotReadableException e, HttpServletRequest request) {
        JacksonException jackson = causa(e, JacksonException.class);
        String param = jackson == null ? null : ruta(jackson);
        if (jackson instanceof UnrecognizedPropertyException) {
            return errores.respuesta(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_unknown",
                    "El campo " + param + " no existe", param);
        }
        if (param != null && !param.isEmpty()) {
            return errores.respuesta(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_invalid",
                    "El campo " + param + " tiene un valor o tipo inválido", param);
        }
        return errores.respuesta(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "invalid_json",
                "El cuerpo de la petición no es un JSON válido", null);
    }

    @ExceptionHandler(DatosInvalidosException.class)
    ResponseEntity<ApiError.Envelope> datosInvalidos(DatosInvalidosException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_invalid",
                e.getMessage(), e.campo());
    }

    @ExceptionHandler({MissingServletRequestPartException.class, MissingServletRequestParameterException.class})
    ResponseEntity<ApiError.Envelope> faltaParametro(Exception e, HttpServletRequest request) {
        String param = e instanceof MissingServletRequestPartException parte
                ? parte.getRequestPartName()
                : ((MissingServletRequestParameterException) e).getParameterName();
        return errores.respuesta(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "parameter_missing",
                "Falta el campo obligatorio " + param, param);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiError.Envelope> archivoGrande(MaxUploadSizeExceededException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "file_too_large",
                "Cada archivo admite hasta 64 KB", null);
    }

    @ExceptionHandler(CredencialNoConfiguradaException.class)
    ResponseEntity<ApiError.Envelope> sinCredencial(CredencialNoConfiguradaException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.BAD_REQUEST, AUTHORITY, "credentials_missing", e.getMessage(), null);
    }

    @ExceptionHandler(CredencialesInvalidasException.class)
    ResponseEntity<ApiError.Envelope> credencialesInvalidas(CredencialesInvalidasException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.UNAUTHORIZED, AUTHENTICATION, "invalid_credentials",
                e.getMessage(), null);
    }

    @ExceptionHandler(CuentaBloqueadaException.class)
    ResponseEntity<ApiError.Envelope> cuentaBloqueada(CuentaBloqueadaException e, HttpServletRequest request) {
        ResponseEntity<ApiError.Envelope> respuesta = errores.respuesta(request, HttpStatus.TOO_MANY_REQUESTS,
                AUTHENTICATION, "account_locked", e.getMessage(), null);
        return ResponseEntity.status(respuesta.getStatusCode())
                .headers(respuesta.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, e.restante().toSeconds())))
                .body(respuesta.getBody());
    }

    @ExceptionHandler(LimiteExcedidoException.class)
    ResponseEntity<ApiError.Envelope> limiteExcedido(LimiteExcedidoException e, HttpServletRequest request) {
        ResponseEntity<ApiError.Envelope> respuesta = errores.respuesta(request, HttpStatus.TOO_MANY_REQUESTS,
                RATE_LIMIT, "rate_limited", e.getMessage(), null);
        return ResponseEntity.status(respuesta.getStatusCode())
                .headers(respuesta.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, e.reintentarEn().toSeconds())))
                .body(respuesta.getBody());
    }

    @ExceptionHandler(EmailYaRegistradoException.class)
    ResponseEntity<ApiError.Envelope> emailRegistrado(EmailYaRegistradoException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.CONFLICT, INVALID_REQUEST, "email_taken", e.getMessage(), "email");
    }

    @ExceptionHandler(TokenInvalidoException.class)
    ResponseEntity<ApiError.Envelope> tokenInvalido(TokenInvalidoException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.BAD_REQUEST, INVALID_REQUEST, "token_invalid", e.getMessage(),
                "token");
    }

    @ExceptionHandler(EmailNoVerificadoException.class)
    ResponseEntity<ApiError.Envelope> emailNoVerificado(EmailNoVerificadoException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.FORBIDDEN, INVALID_REQUEST, "email_not_verified",
                e.getMessage(), null);
    }

    @ExceptionHandler(IdempotenciaConflictoException.class)
    ResponseEntity<ApiError.Envelope> idempotencia(IdempotenciaConflictoException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.CONFLICT, IDEMPOTENCY, "idempotency_key_reused",
                e.getMessage(), "Idempotency-Key");
    }

    @ExceptionHandler({FacturaNoEncontradaException.class, RecursoNoEncontradoException.class,
            MethodArgumentTypeMismatchException.class, NoResourceFoundException.class})
    ResponseEntity<ApiError.Envelope> noEncontrado(Exception e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.NOT_FOUND, INVALID_REQUEST, "resource_missing",
                "El recurso solicitado no existe", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError.Envelope> metodo(HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.METHOD_NOT_ALLOWED, INVALID_REQUEST, "method_not_allowed",
                "Método " + e.getMethod() + " no permitido en esta ruta", null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiError.Envelope> mediaType(HttpMediaTypeNotSupportedException e, HttpServletRequest request) {
        return errores.respuesta(request, HttpStatus.UNSUPPORTED_MEDIA_TYPE, INVALID_REQUEST,
                "unsupported_media_type", "El cuerpo debe enviarse como application/json", null);
    }

    @ExceptionHandler(AutenticacionAutoridadException.class)
    ResponseEntity<ApiError.Envelope> wsaa(AutenticacionAutoridadException e, HttpServletRequest request) {
        return switch (e.motivo()) {
            case CREDENCIAL_INVALIDA -> autoridadNoReintentable(request, "certificate_invalid", e.getMessage(), List.of());
            case SERVICIO_NO_AUTORIZADO -> autoridadNoReintentable(request, "service_not_authorized",
                    "El certificado no tiene autorizado el servicio de facturación electrónica en la autoridad fiscal", List.of());
            case SOLICITUD_RECHAZADA -> autoridadNoReintentable(request, "authority_auth_rejected", e.getMessage(), List.of());
            case RESPUESTA_INVALIDA -> errores.respuesta(request, HttpStatus.BAD_GATEWAY, AUTHORITY, "authority_bad_response",
                    "La autoridad fiscal devolvió una respuesta que no se pudo interpretar", null);
            case AUTORIDAD_NO_DISPONIBLE, TICKET_YA_EMITIDO -> autoridadNoDisponible(request,
                    "La autenticación con la autoridad fiscal no está disponible en este momento");
        };
    }

    @ExceptionHandler(FacturacionAutoridadException.class)
    ResponseEntity<ApiError.Envelope> wsfe(FacturacionAutoridadException e, HttpServletRequest request) {
        List<AuthorityMessage> deAutoridad = e.errores().stream().map(m -> new AuthorityMessage(m.codigo(), m.mensaje())).toList();
        return switch (e.motivo()) {
            case AUTENTICACION_RECHAZADA -> autoridadNoReintentable(request, "authority_auth_rejected", e.getMessage(), deAutoridad);
            case SOLICITUD_RECHAZADA -> autoridadNoReintentable(request, "authority_request_rejected", e.getMessage(), deAutoridad);
            case RESPUESTA_INVALIDA -> errores.respuesta(request, HttpStatus.BAD_GATEWAY, AUTHORITY, "authority_bad_response",
                    "La autoridad fiscal devolvió una respuesta que no se pudo interpretar", null);
            case NUMERACION_OCUPADA -> conReintento(errores.respuesta(request, HttpStatus.SERVICE_UNAVAILABLE, API,
                    "numbering_busy", e.getMessage(), null));
            case AUTORIDAD_NO_DISPONIBLE, RESULTADO_INCIERTO -> autoridadNoDisponible(request,
                    "La facturación de la autoridad fiscal no está disponible en este momento");
        };
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError.Envelope> inesperado(Exception e, HttpServletRequest request) {
        log.error("Error inesperado en {} {} requestId={}",
                request.getMethod(), request.getRequestURI(), RequestIdFilter.de(request), e);
        return errores.respuesta(request, HttpStatus.INTERNAL_SERVER_ERROR, API, "internal_error",
                "Error interno. Informá el Request-Id a soporte.", null);
    }

    /** Errores de la autoridad fiscal que el cliente debe corregir (certificado, autorización, datos): 400. */
    private ResponseEntity<ApiError.Envelope> autoridadNoReintentable(
            HttpServletRequest request, String codigo, String mensaje, List<AuthorityMessage> deAutoridad) {
        return errores.respuesta(request, HttpStatus.BAD_REQUEST, AUTHORITY, codigo, mensaje, null, deAutoridad, null);
    }

    /** Nada se emitió: el cliente puede reintentar con la misma Idempotency-Key. */
    private ResponseEntity<ApiError.Envelope> autoridadNoDisponible(HttpServletRequest request, String mensaje) {
        return conReintento(errores.respuesta(request, HttpStatus.SERVICE_UNAVAILABLE, AUTHORITY, "authority_unavailable",
                mensaje + ". Reintentá con la misma Idempotency-Key.", null));
    }

    private static ResponseEntity<ApiError.Envelope> conReintento(ResponseEntity<ApiError.Envelope> respuesta) {
        return ResponseEntity.status(respuesta.getStatusCode())
                .headers(respuesta.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, REINTENTAR_EN_SEGUNDOS)
                .body(respuesta.getBody());
    }

    /** Ruta del campo en notación JSON, por ejemplo receiver.document_type o vat_breakdown[0].rate. */
    private static String ruta(JacksonException e) {
        StringBuilder ruta = new StringBuilder();
        for (JacksonException.Reference referencia : e.getPath()) {
            if (referencia.getPropertyName() != null) {
                ruta.append(ruta.isEmpty() ? "" : ".").append(referencia.getPropertyName());
            } else if (referencia.getIndex() >= 0) {
                ruta.append('[').append(referencia.getIndex()).append(']');
            }
        }
        return ruta.toString();
    }

    private static <T extends Throwable> T causa(Throwable e, Class<T> tipo) {
        for (Throwable actual = e; actual != null; actual = actual.getCause()) {
            if (tipo.isInstance(actual)) {
                return tipo.cast(actual);
            }
        }
        return null;
    }
}
