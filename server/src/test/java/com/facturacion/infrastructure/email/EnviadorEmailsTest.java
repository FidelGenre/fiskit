package com.facturacion.infrastructure.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.facturacion.application.port.out.BandejaEmailPort.Email;
import com.facturacion.infrastructure.email.BandejaEmailJdbcRepository.Pendiente;
import com.facturacion.infrastructure.email.ProveedorEmail.EnvioFallidoException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EnviadorEmailsTest {

    private static final Instant AHORA = Instant.parse("2026-11-08T12:00:00Z");
    private static final Email EMAIL = new Email("ana@acme.com", "Hola", "texto", "<p>html</p>");

    private final BandejaEmailJdbcRepository bandeja = mock(BandejaEmailJdbcRepository.class);
    private final ProveedorEmail proveedor = mock(ProveedorEmail.class);
    private final EnviadorEmails enviador = new EnviadorEmails(bandeja, proveedor, Clock.fixed(AHORA, ZoneOffset.UTC));

    @Test
    void usaElIdDeLaColaComoClaveDeIdempotencia() {
        Pendiente pendiente = new Pendiente(UUID.randomUUID(), EMAIL, 1);
        when(proveedor.enviar(EMAIL, pendiente.id().toString())).thenReturn("re_123");

        enviador.enviar(pendiente);

        verify(bandeja).marcarEnviado(pendiente.id(), "re_123");
    }

    @Test
    void unErrorTemporalSeReintentaMasTarde() {
        Pendiente pendiente = new Pendiente(UUID.randomUUID(), EMAIL, 3);
        when(proveedor.enviar(any(), anyString())).thenThrow(new EnvioFallidoException("503", true));

        enviador.enviar(pendiente);

        verify(bandeja).reprogramar(pendiente.id(), AHORA.plus(Duration.ofMinutes(2)), "503");
        verify(bandeja, never()).marcarFallido(any(), anyString());
    }

    @Test
    void unErrorPermanenteOElUltimoIntentoLoDanPorFallido() {
        Pendiente permanente = new Pendiente(UUID.randomUUID(), EMAIL, 1);
        Pendiente ultimo = new Pendiente(UUID.randomUUID(), EMAIL, EnviadorEmails.MAXIMO_INTENTOS);
        when(proveedor.enviar(EMAIL, permanente.id().toString())).thenThrow(new EnvioFallidoException("422", false));
        when(proveedor.enviar(EMAIL, ultimo.id().toString())).thenThrow(new EnvioFallidoException("503", true));

        enviador.enviar(permanente);
        enviador.enviar(ultimo);

        verify(bandeja).marcarFallido(eq(permanente.id()), eq("422"));
        verify(bandeja).marcarFallido(eq(ultimo.id()), eq("503"));
    }

    @Test
    void laEsperaCreceHastaUnaHora() {
        assertThat(EnviadorEmails.espera(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(EnviadorEmails.espera(2)).isEqualTo(Duration.ofMinutes(1));
        assertThat(EnviadorEmails.espera(5)).isEqualTo(Duration.ofMinutes(8));
        assertThat(EnviadorEmails.espera(30)).isEqualTo(Duration.ofHours(1));
    }
}
