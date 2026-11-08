package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.command.SesionAdmin;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.EstadoEmpresa;
import com.facturacion.application.port.in.AdministrarPlataformaUseCase.SesionAdminIniciada;
import com.facturacion.application.port.in.CredencialesInvalidasException;
import com.facturacion.application.port.in.CuentaBloqueadaException;
import com.facturacion.application.port.in.DatosInvalidosException;
import com.facturacion.application.port.in.RecursoNoEncontradoException;
import com.facturacion.application.usecase.CuentasDePrueba.AdminsEnMemoria;
import com.facturacion.application.usecase.CuentasDePrueba.HashDePrueba;
import com.facturacion.application.usecase.CuentasDePrueba.PlataformaEnMemoria;
import com.facturacion.application.usecase.CuentasDePrueba.RelojMovil;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AdministrarPlataformaServiceTest {

    private static final String CONTRASENIA = "contraseña-del-admin";
    private static final Duration DURACION = Duration.ofHours(8);

    private final RelojMovil reloj = new RelojMovil(Instant.parse("2026-11-08T12:00:00Z"));
    private final AdminsEnMemoria admins = new AdminsEnMemoria();
    private final PlataformaEnMemoria plataforma = new PlataformaEnMemoria();
    private AdministrarPlataformaService servicio;

    @BeforeEach
    void preparar() {
        servicio = new AdministrarPlataformaService(admins, plataforma, new HashDePrueba(), reloj, DURACION);
        servicio.crearAdminInicial(" Admin@Fiskit.test ", "Fidel", CONTRASENIA);
    }

    @Test
    void elAdminInicialSeCreaUnaSolaVezYNoSePisa() {
        assertThat(admins.porEmail).containsOnlyKeys("admin@fiskit.test");
        assertThat(servicio.crearAdminInicial("admin@fiskit.test", "Otro", "otra-contraseña-larga")).isFalse();
        assertThat(admins.porEmail.get("admin@fiskit.test").hash).isEqualTo("hash:" + CONTRASENIA);
    }

    @Test
    void laContraseniaDelAdminTieneAlMenosDoceCaracteres() {
        assertThatThrownBy(() -> servicio.crearAdminInicial("otro@fiskit.test", "Otro", "once-carac"))
                .isInstanceOf(DatosInvalidosException.class);
        assertThatThrownBy(() -> servicio.crearAdminInicial("no-es-email", "Otro", CONTRASENIA))
                .isInstanceOf(DatosInvalidosException.class);
    }

    @Test
    void elLoginAbreUnaSesionDeOchoHorasYQuedaRegistrado() {
        SesionAdminIniciada sesion = servicio.iniciarSesion("ADMIN@fiskit.test", CONTRASENIA);

        assertThat(sesion.token()).startsWith("adm_").hasSize(47);
        assertThat(sesion.expira()).isEqualTo(reloj.instant().plus(DURACION));
        assertThat(servicio.sesion(sesion.token())).contains(new SesionAdmin(sesion.perfil().id()));
        assertThat(plataforma.acciones).extracting(PlataformaEnMemoria.Accion::accion).containsExactly("LOGIN");

        servicio.cerrarSesion(sesion.token());
        assertThat(servicio.sesion(sesion.token())).isEmpty();
    }

    @Test
    void elLoginDelAdminTambienSeBloqueaPorFuerzaBruta() {
        for (int i = 0; i < ControlIngreso.MAXIMO_FALLOS; i++) {
            assertThatThrownBy(() -> servicio.iniciarSesion("admin@fiskit.test", "incorrecta"))
                    .isInstanceOf(CredencialesInvalidasException.class);
        }
        assertThatThrownBy(() -> servicio.iniciarSesion("admin@fiskit.test", CONTRASENIA))
                .isInstanceOf(CuentaBloqueadaException.class);
        assertThatThrownBy(() -> servicio.iniciarSesion("nadie@fiskit.test", CONTRASENIA))
                .isInstanceOf(CredencialesInvalidasException.class);
    }

    @Test
    void unTokenDeSesionRaroNoSeBusca() {
        assertThat(servicio.sesion(null)).isEmpty();
        assertThat(servicio.sesion("")).isEmpty();
        assertThat(servicio.sesion("x".repeat(500))).isEmpty();
    }

    @Test
    void suspenderExigeMotivoYRegistraLaAccion() {
        SesionAdmin admin = new SesionAdmin(admins.porEmail.get("admin@fiskit.test").id);
        UUID empresa = plataforma.agregarEmpresa();

        assertThatThrownBy(() -> servicio.suspender(admin, empresa, " "))
                .isInstanceOf(DatosInvalidosException.class);
        assertThat(servicio.suspender(admin, empresa, "Uso indebido").estado()).isEqualTo(EstadoEmpresa.SUSPENDIDA);
        // Repetir no cambia nada ni ensucia la auditoría
        servicio.suspender(admin, empresa, "Otra vez");

        assertThat(plataforma.acciones).singleElement().satisfies(a -> {
            assertThat(a.accion()).isEqualTo("SUSPEND_COMPANY");
            assertThat(a.empresa()).isEqualTo(empresa);
            assertThat(a.detalle()).isEqualTo("Uso indebido");
        });

        assertThat(servicio.reactivar(admin, empresa).estado()).isEqualTo(EstadoEmpresa.ACTIVA);
        assertThat(plataforma.acciones).extracting(PlataformaEnMemoria.Accion::accion)
                .containsExactly("SUSPEND_COMPANY", "REACTIVATE_COMPANY");
    }

    @Test
    void unaEmpresaInexistenteResponde404() {
        SesionAdmin admin = new SesionAdmin(UUID.randomUUID());
        assertThatThrownBy(() -> servicio.reactivar(admin, UUID.randomUUID()))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void elMesSeCuentaDesdeElPrimeroEnHoraArgentina() {
        servicio.resumen();
        // 1 de noviembre 00:00 en Argentina (UTC-3) = 03:00 UTC
        assertThat(plataforma.ultimoDesde).isEqualTo(Instant.parse("2026-11-01T03:00:00Z"));
        servicio.empresas("  acme  ");
        assertThat(plataforma.ultimaBusqueda).isEqualTo("acme");
    }
}
