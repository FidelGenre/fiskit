package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.GestionarCuentaUseCase.Perfil;
import com.facturacion.application.port.in.TokenInvalidoException;
import com.facturacion.application.usecase.CuentasDePrueba.BandejaEnMemoria;
import com.facturacion.application.usecase.CuentasDePrueba.HashDePrueba;
import com.facturacion.application.usecase.CuentasDePrueba.RelojMovil;
import com.facturacion.application.usecase.CuentasDePrueba.SesionesEnMemoria;
import com.facturacion.application.usecase.CuentasDePrueba.TokensEnMemoria;
import com.facturacion.application.usecase.CuentasDePrueba.Usuario;
import com.facturacion.application.usecase.CuentasDePrueba.UsuariosEnMemoria;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RecuperarCuentaServiceTest {

    private final RelojMovil reloj = new RelojMovil(Instant.parse("2026-11-08T12:00:00Z"));
    private final UsuariosEnMemoria usuarios = new UsuariosEnMemoria();
    private final SesionesEnMemoria sesiones = new SesionesEnMemoria();
    private final TokensEnMemoria tokens = new TokensEnMemoria();
    private final BandejaEnMemoria bandeja = new BandejaEnMemoria();
    private RecuperarCuentaService servicio;
    private Usuario ana;

    @BeforeEach
    void preparar() {
        NotificadorCuenta notificador = new NotificadorCuenta(tokens, bandeja,
                new PlantillasEmail("Fiskit", "https://app.fiskit.test/"), reloj);
        servicio = new RecuperarCuentaService(usuarios, sesiones, tokens, new HashDePrueba(), notificador, reloj);
        usuarios.registrarEmpresa("Acme", "Ana", "ana@acme.com", "hash:vieja-contraseña");
        ana = usuarios.porEmail.get("ana@acme.com");
    }

    @Test
    void elEnlaceDeVerificacionVerificaElEmailUnaSolaVez() {
        servicio.reenviarVerificacion(sesionDeAna());
        String token = bandeja.tokenDelUltimo();
        assertThat(token).startsWith("vfy_");

        servicio.verificarEmail(token);

        assertThat(ana.verificado).isTrue();
        assertThatThrownBy(() -> servicio.verificarEmail(token)).isInstanceOf(TokenInvalidoException.class);
    }

    @Test
    void conElEmailVerificadoNoReenviaNada() {
        ana.verificado = true;
        servicio.reenviarVerificacion(sesionDeAna());
        assertThat(bandeja.enviados).isEmpty();
    }

    @Test
    void soloValeElUltimoEnlacePedido() {
        servicio.reenviarVerificacion(sesionDeAna());
        String primero = bandeja.tokenDelUltimo();
        servicio.reenviarVerificacion(sesionDeAna());

        assertThatThrownBy(() -> servicio.verificarEmail(primero)).isInstanceOf(TokenInvalidoException.class);
        servicio.verificarEmail(bandeja.tokenDelUltimo());
    }

    @Test
    void unEnlaceVencidoNoSirve() {
        servicio.reenviarVerificacion(sesionDeAna());
        reloj.avanzar(NotificadorCuenta.VIGENCIA_VERIFICACION.plusSeconds(1));
        assertThatThrownBy(() -> servicio.verificarEmail(bandeja.tokenDelUltimo()))
                .isInstanceOf(TokenInvalidoException.class);
    }

    @Test
    void restablecerCambiaLaContraseniaCierraLasSesionesYAvisa() {
        sesiones.crear(ana.id, new byte[] {1}, reloj.instant().plusSeconds(60));
        sesiones.crear(ana.id, new byte[] {2}, reloj.instant().plusSeconds(60));
        ana.bloqueadoHasta = reloj.instant().plusSeconds(600);

        servicio.solicitarRestablecimiento("  ANA@acme.com ");
        String token = bandeja.tokenDelUltimo();
        assertThat(token).startsWith("rst_");
        assertThat(bandeja.ultimo().texto()).contains("https://app.fiskit.test/reset-password?token=");

        servicio.restablecerContrasenia(token, "contraseña-nueva-123");

        assertThat(ana.hash).isEqualTo("hash:contraseña-nueva-123");
        assertThat(ana.bloqueadoHasta).isNull();
        assertThat(ana.verificado).isTrue();
        assertThat(sesiones.vigentes).isEmpty();
        assertThat(bandeja.ultimo().asunto()).startsWith("Cambiaste tu contraseña");
        assertThatThrownBy(() -> servicio.restablecerContrasenia(token, "otra-contraseña-123"))
                .isInstanceOf(TokenInvalidoException.class);
    }

    @Test
    void unaContraseniaInvalidaNoGastaElEnlace() {
        servicio.solicitarRestablecimiento("ana@acme.com");
        String token = bandeja.tokenDelUltimo();

        assertThatThrownBy(() -> servicio.restablecerContrasenia(token, "corta"))
                .isInstanceOf(DatosInvalidosException.class);
        servicio.restablecerContrasenia(token, "ahora-si-es-larga");
        assertThat(ana.hash).isEqualTo("hash:ahora-si-es-larga");
    }

    @Test
    void elEnlaceDeRestablecerVenceEnUnaHora() {
        servicio.solicitarRestablecimiento("ana@acme.com");
        reloj.avanzar(Duration.ofHours(1).plusSeconds(1));
        assertThatThrownBy(() -> servicio.restablecerContrasenia(bandeja.tokenDelUltimo(), "contraseña-nueva-123"))
                .isInstanceOf(TokenInvalidoException.class);
    }

    @Test
    void unEmailSinCuentaOInactivoNoRecibeNadaNiFalla() {
        servicio.solicitarRestablecimiento("nadie@acme.com");
        servicio.solicitarRestablecimiento("");
        servicio.solicitarRestablecimiento(null);
        ana.activo = false;
        servicio.solicitarRestablecimiento("ana@acme.com");
        assertThat(bandeja.enviados).isEmpty();
    }

    @Test
    void unEnlaceDeVerificacionNoSirveParaRestablecer() {
        servicio.reenviarVerificacion(sesionDeAna());
        assertThatThrownBy(() -> servicio.restablecerContrasenia(bandeja.tokenDelUltimo(), "contraseña-nueva-123"))
                .isInstanceOf(TokenInvalidoException.class);
        assertThatThrownBy(() -> servicio.verificarEmail(null)).isInstanceOf(TokenInvalidoException.class);
        assertThatThrownBy(() -> servicio.verificarEmail("x".repeat(500))).isInstanceOf(TokenInvalidoException.class);
    }

    @Test
    void enLaBaseSoloQuedaElHashDelToken() {
        servicio.reenviarVerificacion(sesionDeAna());
        String token = bandeja.tokenDelUltimo();
        assertThat(tokens.tokens.keySet())
                .containsExactly(ByteBuffer.wrap(AutenticarApiKeyService.sha256(token)));
    }

    private SesionPanel sesionDeAna() {
        Perfil perfil = ana.perfil();
        return new SesionPanel(perfil.tenantId(), perfil.usuarioId());
    }
}
