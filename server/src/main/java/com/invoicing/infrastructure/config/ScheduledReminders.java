package com.invoicing.infrastructure.config;

import com.invoicing.application.port.in.CollectionUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Every morning in Argentina: the automatic payment reminders for invoices that are past due. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ScheduledReminders {

    private final CollectionUseCase collections;

    public ScheduledReminders(CollectionUseCase collections) {
        this.collections = collections;
    }

    @Scheduled(cron = "0 0 10 * * *", zone = "America/Argentina/Buenos_Aires")
    void sendDueReminders() {
        collections.sendDueReminders();
    }
}
