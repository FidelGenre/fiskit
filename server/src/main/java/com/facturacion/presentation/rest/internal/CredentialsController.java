package com.facturacion.presentation.rest.internal;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.GestionarCredencialesUseCase;
import com.facturacion.application.port.in.GestionarCredencialesUseCase.RegistrarCredencialCommand;
import com.facturacion.presentation.rest.internal.InternalDtos.CredentialResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Alta de certificados de la autoridad fiscal desde el dashboard. Nunca devuelve el certificado ni la clave. Sin
 * private_key se usa la clave del último pedido de certificado generado para ese CUIT.
 */
@RestController
@RequestMapping(path = "/internal/credentials", produces = MediaType.APPLICATION_JSON_VALUE)
public class CredentialsController {

    private final GestionarCredencialesUseCase credenciales;

    public CredentialsController(GestionarCredencialesUseCase credenciales) {
        this.credenciales = credenciales;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CredentialResponse subir(
            @AuthenticationPrincipal SesionPanel sesion,
            @RequestParam("environment") String environment,
            @RequestParam("cuit") String cuit,
            @RequestPart("certificate") MultipartFile certificado,
            @RequestPart(name = "private_key", required = false) MultipartFile clavePrivada) {
        RegistrarCredencialCommand comando = new RegistrarCredencialCommand(
                InternalDtos.ambiente(environment), cuit, leer("certificate", certificado), clavePrivada == null ? null : leer("private_key", clavePrivada));
        return CredentialResponse.desde(credenciales.registrar(sesion, comando));
    }

    @GetMapping
    public List<CredentialResponse> listar(@AuthenticationPrincipal SesionPanel sesion) {
        return credenciales.listar(sesion).stream().map(CredentialResponse::desde).toList();
    }

    private static byte[] leer(String campo, MultipartFile archivo) {
        try {
            return archivo.getBytes();
        } catch (IOException e) {
            throw new DatosInvalidosException(campo, "No se pudo leer el archivo " + campo);
        }
    }
}
