package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.GestionarApiKeysUseCase.ApiKeyCreada;
import com.facturacion.application.port.in.GestionarApiKeysUseCase.ApiKeyResumen;
import com.facturacion.application.port.in.RecursoNoEncontradoException;
import com.facturacion.application.port.out.ApiKeyRepository;
import com.facturacion.domain.certificado.Ambiente;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class GestionarApiKeysServiceTest {

    private static final SesionPanel SESION = new SesionPanel(UUID.randomUUID(), UUID.randomUUID());

    private final ApiKeyRepository repositorio = mock(ApiKeyRepository.class);
    private final GestionarApiKeysService servicio = new GestionarApiKeysService(repositorio);

    @Test
    void generaUnaClaveConFormatoValidoYGuardaSoloSuHash() {
        when(repositorio.guardar(any(), any(), anyString(), anyString(), any())).thenAnswer(i -> new ApiKeyResumen(
                UUID.randomUUID(), i.getArgument(2), i.getArgument(1), i.getArgument(3), Instant.EPOCH, null, null));

        ApiKeyCreada creada = servicio.crear(SESION, Ambiente.LIVE, null);

        assertThat(creada.secreto()).matches("sk_live_[A-Za-z0-9]{40}");
        assertThat(creada.resumen().prefijo()).isEqualTo(creada.secreto().substring(0, 12));
        assertThat(creada.resumen().nombre()).isEqualTo("Clave de producción");
        ArgumentCaptor<byte[]> hash = ArgumentCaptor.forClass(byte[].class);
        verify(repositorio).guardar(eq(SESION.tenantId()), eq(Ambiente.LIVE), anyString(), anyString(), hash.capture());
        assertThat(hash.getValue()).isEqualTo(AutenticarApiKeyService.sha256(creada.secreto()));
        // La clave generada es válida para el autenticador
        assertThat(creada.toString()).doesNotContain(creada.secreto());
    }

    @Test
    void cadaClaveEsDistinta() {
        when(repositorio.guardar(any(), any(), anyString(), anyString(), any())).thenReturn(
                new ApiKeyResumen(UUID.randomUUID(), "n", Ambiente.TEST, "p", Instant.EPOCH, null, null));

        assertThat(servicio.crear(SESION, Ambiente.TEST, "a").secreto())
                .isNotEqualTo(servicio.crear(SESION, Ambiente.TEST, "a").secreto());
    }

    @Test
    void revocarUnaClaveAjenaOInexistenteEsNoEncontrada() {
        UUID id = UUID.randomUUID();
        when(repositorio.revocar(SESION.tenantId(), id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.revocar(SESION, id)).isInstanceOf(RecursoNoEncontradoException.class);
    }
}
