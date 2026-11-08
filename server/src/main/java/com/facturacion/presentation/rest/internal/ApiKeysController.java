package com.facturacion.presentation.rest.internal;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.GestionarApiKeysUseCase;
import com.facturacion.application.port.in.GestionarApiKeysUseCase.ApiKeyCreada;
import com.facturacion.application.port.in.GestionarCuentaUseCase;
import com.facturacion.domain.certificado.Ambiente;
import com.facturacion.presentation.rest.internal.InternalDtos.ApiKeyResponse;
import com.facturacion.presentation.rest.internal.InternalDtos.CreateApiKeyRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/internal/api-keys", produces = MediaType.APPLICATION_JSON_VALUE)
public class ApiKeysController {

    private final GestionarApiKeysUseCase apiKeys;
    private final GestionarCuentaUseCase cuentas;

    public ApiKeysController(GestionarApiKeysUseCase apiKeys, GestionarCuentaUseCase cuentas) {
        this.apiKeys = apiKeys;
        this.cuentas = cuentas;
    }

    @GetMapping
    public List<ApiKeyResponse> listar(@AuthenticationPrincipal SesionPanel sesion) {
        return apiKeys.listar(sesion).stream().map(k -> ApiKeyResponse.desde(k, null)).toList();
    }

    /**
     * La respuesta es la única vez que se ve el secreto completo. Las claves live exigen el email
     * verificado: emiten facturas con validez fiscal.
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiKeyResponse crear(@AuthenticationPrincipal SesionPanel sesion, @RequestBody CreateApiKeyRequest pedido) {
        Ambiente ambiente = InternalDtos.ambiente(pedido.environment());
        if (ambiente == Ambiente.LIVE) {
            cuentas.exigirEmailVerificado(sesion);
        }
        ApiKeyCreada creada = apiKeys.crear(sesion, ambiente, pedido.name());
        return ApiKeyResponse.desde(creada.resumen(), creada.secreto());
    }

    @PostMapping("/{id}/revoke")
    public ApiKeyResponse revocar(@AuthenticationPrincipal SesionPanel sesion, @PathVariable UUID id) {
        return ApiKeyResponse.desde(apiKeys.revocar(sesion, id), null);
    }
}
