package com.invoicing.infrastructure.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import com.invoicing.infrastructure.email.EmailOutboxJdbcRepository.Pending;
import com.invoicing.infrastructure.email.EmailProvider.SendFailedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EmailSenderTest {

    private static final Instant NOW = Instant.parse("2026-11-08T12:00:00Z");
    private static final Email EMAIL = new Email("ana@acme.com", "Hello", "text", "<p>html</p>");

    private final EmailOutboxJdbcRepository outbox = mock(EmailOutboxJdbcRepository.class);
    private final EmailProvider provider = mock(EmailProvider.class);
    private final EmailSender sender = new EmailSender(outbox, provider, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void usesTheOutboxIdAsIdempotencyKey() {
        Pending item = new Pending(UUID.randomUUID(), EMAIL, 1);
        when(provider.send(EMAIL, item.id().toString())).thenReturn("re_123");

        sender.send(item);

        verify(outbox).markSent(item.id(), "re_123");
    }

    @Test
    void temporaryErrorIsRetriedLater() {
        Pending item = new Pending(UUID.randomUUID(), EMAIL, 3);
        when(provider.send(any(), anyString())).thenThrow(new SendFailedException("503", true));

        sender.send(item);

        verify(outbox).reschedule(item.id(), NOW.plus(Duration.ofMinutes(2)), "503");
        verify(outbox, never()).markFailed(any(), anyString());
    }

    @Test
    void permanentErrorOrLastAttemptMarksItFailed() {
        Pending permanent = new Pending(UUID.randomUUID(), EMAIL, 1);
        Pending last = new Pending(UUID.randomUUID(), EMAIL, EmailSender.MAX_ATTEMPTS);
        when(provider.send(EMAIL, permanent.id().toString())).thenThrow(new SendFailedException("422", false));
        when(provider.send(EMAIL, last.id().toString())).thenThrow(new SendFailedException("503", true));

        sender.send(permanent);
        sender.send(last);

        verify(outbox).markFailed(eq(permanent.id()), eq("422"));
        verify(outbox).markFailed(eq(last.id()), eq("503"));
    }

    @Test
    void backoffGrowsUpToOneHour() {
        assertThat(EmailSender.backoff(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(EmailSender.backoff(2)).isEqualTo(Duration.ofMinutes(1));
        assertThat(EmailSender.backoff(5)).isEqualTo(Duration.ofMinutes(8));
        assertThat(EmailSender.backoff(30)).isEqualTo(Duration.ofHours(1));
    }
}
