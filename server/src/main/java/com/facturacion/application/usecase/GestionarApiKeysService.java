package com.facturacion.application.usecase;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.GestionarApiKeysUseCase;
import com.facturacion.application.port.in.RecursoNoEncontradoException;
import com.facturacion.application.port.out.ApiKeyRepository;
import com.facturacion.domain.certificado.Ambiente;
import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;

public class GestionarApiKeysService implements GestionarApiKeysUseCase {

    private static final String ALFABETO = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    /** 40 caracteres de base 62: unos 238 bits de entropía. */
    private static final int LARGO_ALEATORIO = 40;
    private static final int LARGO_PREFIJO = 12;

    private final ApiKeyRepository apiKeys;
    private final SecureRandom random = new SecureRandom();

    public GestionarApiKeysService(ApiKeyRepository apiKeys) {
        this.apiKeys = apiKeys;
    }

    @Override
    public ApiKeyCreada crear(SesionPanel sesion, Ambiente ambiente, String nombre) {
        if (ambiente == null) {
            throw new DatosInvalidosException("environment", "El ambiente debe ser test o live");
        }
        String nombreFinal = nombre == null || nombre.isBlank()
                ? (ambiente == Ambiente.LIVE ? "Clave de producción" : "Clave de test")
                : nombre.strip();
        if (nombreFinal.length() > 60) {
            throw new DatosInvalidosException("name", "El nombre admite hasta 60 caracteres");
        }
        String secreto = "sk_" + (ambiente == Ambiente.LIVE ? "live" : "test") + "_" + aleatorio();
        ApiKeyResumen resumen = apiKeys.guardar(sesion.tenantId(), ambiente, nombreFinal,
                secreto.substring(0, LARGO_PREFIJO), AutenticarApiKeyService.sha256(secreto));
        return new ApiKeyCreada(resumen, secreto);
    }

    @Override
    public List<ApiKeyResumen> listar(SesionPanel sesion) {
        return apiKeys.listar(sesion.tenantId());
    }

    @Override
    public ApiKeyResumen revocar(SesionPanel sesion, UUID apiKeyId) {
        return apiKeys.revocar(sesion.tenantId(), apiKeyId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la API key " + apiKeyId));
    }

    private String aleatorio() {
        StringBuilder texto = new StringBuilder(LARGO_ALEATORIO);
        for (int i = 0; i < LARGO_ALEATORIO; i++) {
            texto.append(ALFABETO.charAt(random.nextInt(ALFABETO.length())));
        }
        return texto.toString();
    }
}
