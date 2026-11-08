package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.ConsultarPanelUseCase.EventoFactura;
import com.facturacion.application.port.in.ConsultarPanelUseCase.ResumenPanel;
import com.facturacion.application.port.out.PanelRepository;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConsultarPanelServiceTest {

    private static final SesionPanel SESION = new SesionPanel(UUID.randomUUID(), UUID.randomUUID());

    private final List<Instant[]> rangos = new ArrayList<>();
    private final List<Integer> limites = new ArrayList<>();
    private final PanelRepository repositorio = new PanelRepository() {
        @Override
        public Conteo contar(UUID tenantId, Ambiente ambiente, Instant desde, Instant hasta) {
            rangos.add(new Instant[] {desde, hasta});
            return rangos.size() == 1 ? new Conteo(9, 1, 2) : new Conteo(3, 3, 0);
        }

        @Override
        public List<EventoFactura> eventosRecientes(UUID tenantId, Ambiente ambiente, int limite) {
            limites.add(limite);
            return List.of();
        }
    };

    @Test
    void comparaElMesEnCursoConElMismoTramoDelMesAnteriorEnHoraArgentina() {
        // 7 de noviembre 12:00 en Argentina (UTC-3)
        Instant ahora = Instant.parse("2026-11-07T15:00:00Z");
        var servicio = new ConsultarPanelService(repositorio, Clock.fixed(ahora, ZoneOffset.UTC), 1000);

        ResumenPanel resumen = servicio.resumen(SESION, Ambiente.LIVE);

        assertThat(rangos.get(0)).containsExactly(
                Instant.parse("2026-11-01T03:00:00Z"), Instant.parse("2026-12-01T03:00:00Z"));
        assertThat(rangos.get(1)).containsExactly(
                Instant.parse("2026-10-01T03:00:00Z"), Instant.parse("2026-10-07T15:00:00Z"));
        assertThat(resumen.autorizadas()).isEqualTo(9);
        assertThat(resumen.autorizadasPeriodoAnterior()).isEqualTo(3);
        assertThat(resumen.tasaExito()).isEqualTo(0.9);
        assertThat(resumen.tasaExitoPeriodoAnterior()).isEqualTo(0.5);
        assertThat(resumen.enCurso()).isEqualTo(2);
        assertThat(resumen.cuotaMensual()).isEqualTo(1000);
    }

    @Test
    void elTramoAnteriorNoSuperaElMesAnteriorCuandoEsMasCorto() {
        // 31 de marzo: febrero tiene 28 días
        Instant ahora = Instant.parse("2026-03-31T20:00:00Z");
        var servicio = new ConsultarPanelService(repositorio, Clock.fixed(ahora, ZoneOffset.UTC), 1000);

        servicio.resumen(SESION, Ambiente.TEST);

        assertThat(rangos.get(1)[1]).isEqualTo(Instant.parse("2026-03-01T03:00:00Z"));
    }

    @Test
    void sinFacturasFinalizadasLaTasaDeExitoEsNula() {
        PanelRepository vacio = new PanelRepository() {
            @Override
            public Conteo contar(UUID tenantId, Ambiente ambiente, Instant desde, Instant hasta) {
                return new Conteo(0, 0, 4);
            }

            @Override
            public List<EventoFactura> eventosRecientes(UUID tenantId, Ambiente ambiente, int limite) {
                return List.of();
            }
        };

        assertThat(new ConsultarPanelService(vacio, Clock.systemUTC(), 10).resumen(SESION, Ambiente.LIVE).tasaExito())
                .isNull();
    }

    @Test
    void acotaElLimiteDeEventos() {
        var servicio = new ConsultarPanelService(repositorio, Clock.systemUTC(), 10);

        servicio.eventos(SESION, Ambiente.LIVE, 10_000);
        servicio.eventos(SESION, Ambiente.LIVE, 0);

        assertThat(limites).containsExactly(200, 1);
    }
}
