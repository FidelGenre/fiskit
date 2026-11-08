package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.facturacion.application.command.ContextoTenant;
import com.facturacion.application.port.in.LimitarUsoUseCase.Consumo;
import com.facturacion.application.port.in.LimiteExcedidoException;
import com.facturacion.application.port.out.ContadorUsoPort;
import com.facturacion.application.usecase.LimitarUsoService.Limites;
import com.facturacion.application.usecase.LimitarUsoService.Regla;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LimitarUsoServiceTest {

    private static final Instant AHORA = Instant.parse("2026-11-08T12:00:20Z");
    private static final ContextoTenant LIVE = new ContextoTenant(UUID.randomUUID(), Ambiente.LIVE);
    private static final ContextoTenant TEST = new ContextoTenant(LIVE.tenantId(), Ambiente.TEST);

    private final ContadorEnMemoria contador = new ContadorEnMemoria();
    private Clock reloj = Clock.fixed(AHORA, ZoneOffset.UTC);

    private LimitarUsoService servicio() {
        return new LimitarUsoService(contador, reloj, new Limites(
                new Regla(3, Duration.ofMinutes(1)), new Regla(2, Duration.ofMinutes(1)),
                new Regla(2, Duration.ofMinutes(15)), new Regla(1, Duration.ofHours(1)), new Regla(1, Duration.ofHours(1))));
    }

    @Test
    void permiteHastaElMaximoYDespuesRechazaInformandoCuandoReintentar() {
        LimitarUsoService servicio = servicio();

        assertThat(servicio.api(LIVE)).isEqualTo(new Consumo(true, 3, 2, Duration.ofSeconds(40)));
        servicio.api(LIVE);
        assertThat(servicio.api(LIVE).restante()).isZero();
        Consumo excedido = servicio.api(LIVE);

        assertThat(excedido.permitido()).isFalse();
        assertThat(excedido.restante()).isZero();
        assertThat(excedido.reinicio()).isEqualTo(Duration.ofSeconds(40));
        assertThatThrownBy(excedido::exigir).isInstanceOf(LimiteExcedidoException.class)
                .hasMessageContaining("40 segundos");
    }

    @Test
    void cadaAmbienteYCadaEmpresaTienenSuPropioContador() {
        LimitarUsoService servicio = servicio();
        servicio.api(TEST);
        servicio.api(TEST);

        assertThat(servicio.api(TEST).permitido()).isFalse();
        assertThat(servicio.api(LIVE).permitido()).isTrue();
        assertThat(servicio.api(new ContextoTenant(UUID.randomUUID(), Ambiente.TEST)).permitido()).isTrue();
    }

    @Test
    void laVentanaSiguienteEmpiezaDeCero() {
        servicio().api(TEST);
        servicio().api(TEST);
        assertThat(servicio().api(TEST).permitido()).isFalse();

        reloj = Clock.fixed(AHORA.plusSeconds(40), ZoneOffset.UTC);
        assertThat(servicio().api(TEST).permitido()).isTrue();
    }

    @Test
    void loginYAltaCuentanPorIpSinGuardarLaIp() {
        LimitarUsoService servicio = servicio();
        servicio.login("200.1.2.3");
        servicio.login("200.1.2.3");

        assertThat(servicio.login("200.1.2.3").permitido()).isFalse();
        assertThat(servicio.login("200.1.2.4").permitido()).isTrue();
        assertThat(servicio.alta("200.1.2.3").permitido()).isTrue();
        assertThat(servicio.alta("200.1.2.3").permitido()).isFalse();
        assertThat(servicio.recuperacion("200.1.2.3").permitido()).isTrue();
        assertThat(servicio.recuperacion("200.1.2.3").permitido()).isFalse();
        assertThat(contador.contadores.keySet()).noneMatch(clave -> clave.contains("200.1.2"));
    }

    @Test
    void limpiaLasVentanasDeMasDeUnDia() {
        servicio().limpiar();
        assertThat(contador.borradoAntesDe).isEqualTo(AHORA.minus(Duration.ofDays(1)));
    }

    @Test
    void rechazaReglasInvalidas() {
        assertThatThrownBy(() -> new Regla(0, Duration.ofMinutes(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Regla(5, Duration.ofMillis(10))).isInstanceOf(IllegalArgumentException.class);
    }

    private static final class ContadorEnMemoria implements ContadorUsoPort {

        final Map<String, Integer> contadores = new HashMap<>();
        Instant borradoAntesDe;

        @Override
        public int registrar(String clave, Instant inicioVentana) {
            return contadores.merge(clave + "@" + inicioVentana, 1, Integer::sum);
        }

        @Override
        public void borrarAnteriores(Instant antesDe) {
            borradoAntesDe = antesDe;
        }
    }
}
