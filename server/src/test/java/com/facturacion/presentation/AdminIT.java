package com.facturacion.presentation;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.facturacion.support.PostgresIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Panel de admin de la plataforma contra PostgreSQL real: el admin inicial, la lectura entre
 * empresas (con RLS) y la suspensión.
 *
 * <p>Platform admin panel against a real PostgreSQL: bootstrap admin, cross-company reads under RLS,
 * and suspension.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminIT extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private String admin;

    @BeforeEach
    void iniciarSesion() throws Exception {
        String respuesta = loginAdmin(EMAIL_ADMIN, CONTRASENIA_ADMIN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin.email").value(EMAIL_ADMIN))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        admin = JsonPath.read(respuesta, "$.session_token");
    }

    @Test
    void listaLasEmpresasConSusFacturasAunqueTenganRls() throws Exception {
        String nombre = "Busqueda " + UUID.randomUUID();
        UUID empresa = registrarEmpresa(nombre).empresa();
        insertarFacturaAutorizada(empresa);

        comoAdmin(get("/internal/admin/companies").param("q", nombre.substring(0, 20)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value(nombre))
                .andExpect(jsonPath("$[0].status").value("active"))
                .andExpect(jsonPath("$[0].owner_name").value("Ana"))
                .andExpect(jsonPath("$[0].invoices_total").value(1))
                .andExpect(jsonPath("$[0].invoices_this_month").value(1));
        comoAdmin(get("/internal/admin/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companies").isNumber())
                .andExpect(jsonPath("$.invoices_this_month").isNumber());
    }

    @Test
    void elPermisoDeAdminNoSeFiltraALaEmpresa() throws Exception {
        // Después de usar el panel de admin, una empresa sigue viendo solo sus facturas
        Alta otra = registrarEmpresa("Otra " + UUID.randomUUID());
        insertarFacturaAutorizada(registrarEmpresa("Con factura " + UUID.randomUUID()).empresa());
        comoAdmin(get("/internal/admin/companies")).andExpect(status().isOk());

        mvc.perform(get("/internal/dashboard/summary").param("environment", "live")
                        .header("X-Internal-Token", TOKEN_INTERNO).header("X-Session-Token", otra.sesion()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoices_authorized").value(0));
    }

    @Test
    void suspenderCortaElAccesoYQuedaEnLaActividad() throws Exception {
        Alta alta = registrarEmpresa("Suspendida " + UUID.randomUUID());

        comoAdmin(post("/internal/admin/companies/" + alta.empresa() + "/suspend")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.param").value("reason"));
        comoAdmin(post("/internal/admin/companies/" + alta.empresa() + "/suspend")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"Falta de pago\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("suspended"));

        cuenta(alta.sesion()).andExpect(status().isUnauthorized());

        comoAdmin(get("/internal/admin/activity"))
                .andExpect(jsonPath("$[0].action").value("suspend_company"))
                .andExpect(jsonPath("$[0].company_id").value(alta.empresa().toString()))
                .andExpect(jsonPath("$[0].details").value("Falta de pago"))
                .andExpect(jsonPath("$[0].admin_email").value(EMAIL_ADMIN));

        comoAdmin(post("/internal/admin/companies/" + alta.empresa() + "/reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("active"));
        cuenta(alta.sesion()).andExpect(status().isOk());
    }

    @Test
    void lasSesionesDeAdminYDeEmpresaNoSeMezclan() throws Exception {
        Alta alta = registrarEmpresa("Mezcla " + UUID.randomUUID());

        // Una sesión de empresa no entra al panel de admin
        mvc.perform(get("/internal/admin/companies").header("X-Internal-Token", TOKEN_INTERNO)
                        .header("X-Session-Token", alta.sesion()))
                .andExpect(status().isUnauthorized());
        // Su token tampoco sirve como sesión de admin
        mvc.perform(get("/internal/admin/companies").header("X-Internal-Token", TOKEN_INTERNO)
                        .header("X-Admin-Session-Token", alta.sesion()))
                .andExpect(status().isUnauthorized());
        // Y una sesión de admin no entra a las rutas de una empresa
        comoAdmin(get("/internal/account")).andExpect(status().isUnauthorized());
        comoAdmin(get("/internal/api-keys")).andExpect(status().isUnauthorized());
        // Sin el token interno, nada
        mvc.perform(get("/internal/admin/companies").header("X-Admin-Session-Token", admin))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cerrarLaSesionDeAdminLaInvalida() throws Exception {
        comoAdmin(post("/internal/admin/auth/logout")).andExpect(status().isNoContent());
        comoAdmin(get("/internal/admin/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void unaContraseniaIncorrectaNoEntra() throws Exception {
        loginAdmin(EMAIL_ADMIN, "incorrecta-123").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("invalid_credentials"));
        // El alta pública no crea admins: un usuario de empresa no entra al panel
        loginAdmin("ana@acme.test", "contraseña-de-prueba").andExpect(status().isUnauthorized());
    }

    @Test
    void lasSondasDeSaludResponden() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    private ResultActions loginAdmin(String email, String contrasenia) throws Exception {
        return mvc.perform(post("/internal/admin/auth/login").header("X-Internal-Token", TOKEN_INTERNO)
                .header("X-Client-Ip", ipAleatoria())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, contrasenia)));
    }

    private ResultActions comoAdmin(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("X-Internal-Token", TOKEN_INTERNO).header("X-Admin-Session-Token", admin));
    }

    private ResultActions cuenta(String sesion) throws Exception {
        return mvc.perform(get("/internal/account").header("X-Internal-Token", TOKEN_INTERNO)
                .header("X-Session-Token", sesion));
    }

    private Alta registrarEmpresa(String nombre) throws Exception {
        String respuesta = mvc.perform(post("/internal/auth/signup").header("X-Internal-Token", TOKEN_INTERNO)
                        .header("X-Client-Ip", ipAleatoria())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company_name": "%s", "name": "Ana", "email": "%s@acme.test",
                                 "password": "contraseña-de-prueba"}""".formatted(nombre, UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return new Alta(UUID.fromString(JsonPath.read(respuesta, "$.account.company_id")),
                JsonPath.read(respuesta, "$.session_token"));
    }

    /** Factura live autorizada de este mes, insertada directo en la base. */
    private static void insertarFacturaAutorizada(UUID empresa) throws Exception {
        UUID credencial = UUID.randomUUID();
        try (Connection conexion = conexionAdmin(); Statement sentencia = conexion.createStatement()) {
            sentencia.execute("""
                    INSERT INTO credentials (id, tenant_id, environment, cuit_ciphertext, cuit_hash,
                        certificate_ciphertext, private_key_ciphertext, wrapped_dek, kek_id, certificate_sha256,
                        valid_from, valid_until)
                    VALUES ('%s', '%s', 'LIVE', '\\x00', '\\x01', '\\x00', '\\x00', '\\x00', 'k', '\\x00',
                        now(), now() + interval '1 year')
                    """.formatted(credencial, empresa));
            sentencia.execute("""
                    INSERT INTO invoices (tenant_id, credential_id, environment, issuer_cuit_hash, request_hash,
                        status, point_of_sale, voucher_type, voucher_number, voucher_date, concept,
                        receiver_doc_type, receiver_doc_number, receiver_vat_condition_id, total_amount,
                        request_payload, cae, cae_due_date)
                    VALUES ('%s', '%s', 'LIVE', '\\x01', '\\x00', 'AUTHORIZED', 1, 11, 1, current_date, 1,
                        99, 0, 5, 100, '{}', '12345678901234', current_date + 10)
                    """.formatted(empresa, credencial));
        }
    }

    private record Alta(UUID empresa, String sesion) {
    }
}
