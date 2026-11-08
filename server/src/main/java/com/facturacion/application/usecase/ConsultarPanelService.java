package com.facturacion.application.usecase;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.ConsultarPanelUseCase;
import com.facturacion.application.port.out.PanelRepository;
import com.facturacion.application.port.out.PanelRepository.Conteo;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

public class ConsultarPanelService implements ConsultarPanelUseCase {

    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final int LIMITE_MAXIMO = 200;

    private final PanelRepository panel;
    private final Clock clock;
    private final long cuotaMensual;

    public ConsultarPanelService(PanelRepository panel, Clock clock, long cuotaMensual) {
        this.panel = panel;
        this.clock = clock;
        this.cuotaMensual = cuotaMensual;
    }

    @Override
    public ResumenPanel resumen(SesionPanel sesion, Ambiente ambiente) {
        Instant ahora = clock.instant();
        ZonedDateTime inicioMes = ahora.atZone(ARGENTINA).withDayOfMonth(1).toLocalDate().atStartOfDay(ARGENTINA);
        ZonedDateTime inicioMesAnterior = inicioMes.minusMonths(1);
        // Mismo tramo transcurrido, para no comparar 7 días contra un mes entero
        Instant finTramoAnterior = min(
                inicioMesAnterior.toInstant().plus(Duration.between(inicioMes.toInstant(), ahora)),
                inicioMes.toInstant());

        // El mes en curso va hasta el inicio del siguiente y no hasta "ahora": los relojes de la
        // aplicación y de la base nunca coinciden del todo, y una factura recién creada podría quedar afuera
        Conteo actual = panel.contar(sesion.tenantId(), ambiente, inicioMes.toInstant(), inicioMes.plusMonths(1).toInstant());
        Conteo anterior = panel.contar(sesion.tenantId(), ambiente, inicioMesAnterior.toInstant(), finTramoAnterior);
        return new ResumenPanel(ambiente, inicioMes.toInstant(), actual.autorizadas(), anterior.autorizadas(),
                actual.rechazadas(), actual.enCurso(), tasaExito(actual), tasaExito(anterior), cuotaMensual);
    }

    @Override
    public List<EventoFactura> eventos(SesionPanel sesion, Ambiente ambiente, int limite) {
        return panel.eventosRecientes(sesion.tenantId(), ambiente, Math.clamp(limite, 1, LIMITE_MAXIMO));
    }

    private static Double tasaExito(Conteo conteo) {
        long finalizadas = conteo.autorizadas() + conteo.rechazadas();
        return finalizadas == 0 ? null : (double) conteo.autorizadas() / finalizadas;
    }

    private static Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }
}
