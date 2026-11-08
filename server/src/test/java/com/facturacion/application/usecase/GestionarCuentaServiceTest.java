package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.CredencialesInvalidasException;
import com.facturacion.application.port.in.CuentaBloqueadaException;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.EmailNoVerificadoException;
import com.facturacion.application.usecase.CuentasDePrueba.BandejaEnMemoria;
import com.facturacion.application.usecase.CuentasDePrueba.HashDePrueba;
import com.facturacion.application.usecase.CuentasDePrueba.RelojMovil;
import com.facturacion.application.usecase.CuentasDePrueba.SesionesEnMemoria;
import com.facturacion.application.usecase.CuentasDePrueba.TokensEnMemoria;
import com.facturacion.application.usecase.CuentasDePrueba.UsuariosEnMemoria;
import com.facturacion.application.port.in.GestionarCuentaUseCase.Perfil;
import com.facturacion.application.port.in.GestionarCuentaUseCase.RegistrarCuentaCommand;
import com.facturacion.application.port.in.GestionarCuentaUseCase.SesionIniciada;
import com.facturacion.application.port.out.EmailYaRegistradoException;
import com.facturacion.application.port.out.HashContraseniaPort;
import com.facturacion.application.port.out.SesionRepository;
import com.facturacion.application.port.out.UsuarioRepository;
import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GestionarCuentaServiceTest {

    private static final String CONTRASENIA = "una-contraseña-larga";
    private static final Duration DURACION_SESION = Duration.ofDays(7);

    private final RelojMovil reloj = new RelojMovil(Instant.parse("2026-11-08T12:00:00Z"));
    private final HashDePrueba hash = new HashDePrueba();
    private final UsuariosEnMemoria usuarios = new UsuariosEnMemoria();
    private final SesionesEnMemoria sesiones = new SesionesEnMemoria();
    private final BandejaEnMemoria bandeja = new BandejaEnMemoria();
    private GestionarCuentaService servicio;

    @BeforeEach
    void preparar() {
        NotificadorCuenta notificador = new NotificadorCuenta(new TokensEnMemoria(), bandeja,
                new PlantillasEmail("Fiskit", "https://app.fiskit.test"), reloj);
        servicio = new GestionarCuentaService(usuarios, sesiones, hash, notificador, reloj, DURACION_SESION);
    }

    @Test
    void registraLaEmpresaYAbreUnaSesion() {
        SesionIniciada sesion = servicio.registrar(
                new RegistrarCuentaCommand("  Acme S.A. ", "Ana", "  Ana@Acme.COM ", CONTRASENIA));

        assertThat(sesion.perfil().empresa()).isEqualTo("Acme S.A.");
        assertThat(sesion.perfil().email()).isEqualTo("ana@acme.com");
        assertThat(sesion.token()).startsWith("ses_").hasSize(47);
        assertThat(sesion.expira()).isEqualTo(reloj.instant().plus(DURACION_SESION));
        // Se guarda el hash del token, nunca el token
        assertThat(sesiones.vigentes.keySet()).containsExactly(ByteBuffer.wrap(AutenticarApiKeyService.sha256(sesion.token())));
        // Y la contraseña, solo hasheada
        assertThat(usuarios.porEmail.get("ana@acme.com").hash).isEqualTo("hash:" + CONTRASENIA);
        // Arranca sin verificar y con el email de verificación en la cola
        assertThat(sesion.perfil().emailVerificado()).isFalse();
        assertThat(bandeja.enviados).singleElement()
                .satisfies(email -> {
                    assertThat(email.para()).isEqualTo("ana@acme.com");
                    assertThat(email.texto()).contains("https://app.fiskit.test/verify-email?token=vfy_");
                });
    }

    @Test
    void exigirEmailVerificadoRechazaHastaQueSeVerifique() {
        SesionIniciada sesion = registrarAna();
        SesionPanel panel = new SesionPanel(sesion.perfil().tenantId(), sesion.perfil().usuarioId());

        assertThatThrownBy(() -> servicio.exigirEmailVerificado(panel)).isInstanceOf(EmailNoVerificadoException.class);
        usuarios.marcarEmailVerificado(sesion.perfil().usuarioId());
        servicio.exigirEmailVerificado(panel);
    }

    @Test
    void validaLosDatosDelAlta() {
        assertCampoInvalido(new RegistrarCuentaCommand(" ", "Ana", "ana@acme.com", CONTRASENIA), "company_name");
        assertCampoInvalido(new RegistrarCuentaCommand("Acme", "", "ana@acme.com", CONTRASENIA), "name");
        assertCampoInvalido(new RegistrarCuentaCommand("Acme", "Ana", "ana@", CONTRASENIA), "email");
        assertCampoInvalido(new RegistrarCuentaCommand("Acme", "Ana", "ana@acme.com", "corta"), "password");
        assertCampoInvalido(new RegistrarCuentaCommand("Acme", "Ana", "ana@acme.com", "x".repeat(129)), "password");
        assertCampoInvalido(new RegistrarCuentaCommand("A".repeat(201), "Ana", "ana@acme.com", CONTRASENIA), "company_name");
        assertThat(usuarios.porEmail).isEmpty();
    }

    @Test
    void unEmailRepetidoNoCreaOtraCuenta() {
        registrarAna();
        assertThatThrownBy(() -> servicio.registrar(
                new RegistrarCuentaCommand("Otra", "Ana", "ANA@acme.com", CONTRASENIA)))
                .isInstanceOf(EmailYaRegistradoException.class);
    }

    @Test
    void iniciaSesionConEmailSinImportarMayusculas() {
        registrarAna();

        SesionIniciada sesion = servicio.iniciarSesion(" ANA@acme.com", CONTRASENIA);

        assertThat(sesion.perfil().nombre()).isEqualTo("Ana");
        assertThat(sesiones.vigentes).hasSize(2);
    }

    @Test
    void unaContraseniaIncorrectaNoDiceSiElEmailExiste() {
        registrarAna();

        assertThatThrownBy(() -> servicio.iniciarSesion("ana@acme.com", "otra-contraseña"))
                .isInstanceOf(CredencialesInvalidasException.class)
                .hasMessage("Email o contraseña incorrectos");
        int verificacionesAntes = hash.verificaciones;
        assertThatThrownBy(() -> servicio.iniciarSesion("nadie@acme.com", CONTRASENIA))
                .isInstanceOf(CredencialesInvalidasException.class)
                .hasMessage("Email o contraseña incorrectos");
        // También con un email inexistente se verifica un hash, para que tarde lo mismo
        assertThat(hash.verificaciones).isEqualTo(verificacionesAntes + 1);
    }

    @Test
    void bloqueaLaCuentaTrasCincoFallosSeguidosYLaLiberaAlPasarElTiempo() {
        registrarAna();
        for (int i = 0; i < GestionarCuentaService.MAXIMO_FALLOS; i++) {
            assertThatThrownBy(() -> servicio.iniciarSesion("ana@acme.com", "mal-mal-mal"))
                    .isInstanceOf(CredencialesInvalidasException.class);
        }

        // Bloqueada: ni siquiera la contraseña correcta entra
        assertThatThrownBy(() -> servicio.iniciarSesion("ana@acme.com", CONTRASENIA))
                .isInstanceOf(CuentaBloqueadaException.class)
                .satisfies(e -> assertThat(((CuentaBloqueadaException) e).restante())
                        .isEqualTo(GestionarCuentaService.DURACION_BLOQUEO));

        reloj.avanzar(GestionarCuentaService.DURACION_BLOQUEO.plusSeconds(1));
        assertThat(servicio.iniciarSesion("ana@acme.com", CONTRASENIA).perfil().email()).isEqualTo("ana@acme.com");
        assertThat(usuarios.porEmail.get("ana@acme.com").fallos).isZero();
    }

    @Test
    void unIngresoCorrectoReiniciaLosFallos() {
        registrarAna();
        assertThatThrownBy(() -> servicio.iniciarSesion("ana@acme.com", "mal-mal-mal"))
                .isInstanceOf(CredencialesInvalidasException.class);
        servicio.iniciarSesion("ana@acme.com", CONTRASENIA);
        assertThat(usuarios.porEmail.get("ana@acme.com").fallos).isZero();
    }

    @Test
    void unUsuarioInactivoNoEntra() {
        registrarAna();
        usuarios.porEmail.get("ana@acme.com").activo = false;
        assertThatThrownBy(() -> servicio.iniciarSesion("ana@acme.com", CONTRASENIA))
                .isInstanceOf(CredencialesInvalidasException.class);
    }

    @Test
    void cerrarSesionRevocaElToken() {
        SesionIniciada sesion = registrarAna();

        servicio.cerrarSesion(sesion.token());
        servicio.cerrarSesion(null);

        assertThat(sesiones.vigentes).isEmpty();
    }

    private SesionIniciada registrarAna() {
        return servicio.registrar(new RegistrarCuentaCommand("Acme S.A.", "Ana", "ana@acme.com", CONTRASENIA));
    }

    private void assertCampoInvalido(RegistrarCuentaCommand command, String campo) {
        assertThatThrownBy(() -> servicio.registrar(command))
                .isInstanceOf(DatosInvalidosException.class)
                .satisfies(e -> assertThat(((DatosInvalidosException) e).campo()).isEqualTo(campo));
    }
}
