package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.ManageApiKeysUseCase.CreatedApiKey;
import com.invoicing.application.port.in.ManageApiKeysUseCase.ApiKeySummary;
import com.invoicing.application.port.in.ResourceNotFoundException;
import com.invoicing.application.port.out.ApiKeyRepository;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ManageApiKeysServiceTest {

    private static final DashboardSession SESSION = new DashboardSession(UUID.randomUUID(), UUID.randomUUID());

    private final ApiKeyRepository repository = mock(ApiKeyRepository.class);
    private final ManageApiKeysService service = new ManageApiKeysService(repository);

    @Test
    void generatesAWellFormedKeyAndStoresOnlyItsHash() {
        when(repository.save(any(), any(), anyString(), anyString(), any())).thenAnswer(i -> new ApiKeySummary(
                UUID.randomUUID(), i.getArgument(2), i.getArgument(1), i.getArgument(3), Instant.EPOCH, null, null));

        CreatedApiKey created = service.create(SESSION, Environment.LIVE, null);

        assertThat(created.secret()).matches("sk_live_[A-Za-z0-9]{40}");
        assertThat(created.summary().prefix()).isEqualTo(created.secret().substring(0, 12));
        assertThat(created.summary().name()).isEqualTo("Clave de producción");
        ArgumentCaptor<byte[]> hash = ArgumentCaptor.forClass(byte[].class);
        verify(repository).save(eq(SESSION.tenantId()), eq(Environment.LIVE), anyString(), anyString(), hash.capture());
        assertThat(hash.getValue()).isEqualTo(AuthenticateApiKeyService.sha256(created.secret()));
        // La clave generada es válida para el autenticador
        assertThat(created.toString()).doesNotContain(created.secret());
    }

    @Test
    void eachKeyIsDifferent() {
        when(repository.save(any(), any(), anyString(), anyString(), any())).thenReturn(
                new ApiKeySummary(UUID.randomUUID(), "n", Environment.TEST, "p", Instant.EPOCH, null, null));

        assertThat(service.create(SESSION, Environment.TEST, "a").secret())
                .isNotEqualTo(service.create(SESSION, Environment.TEST, "a").secret());
    }

    @Test
    void revokingAForeignOrMissingKeyIsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.revoke(SESSION.tenantId(), id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.revoke(SESSION, id)).isInstanceOf(ResourceNotFoundException.class);
    }
}
