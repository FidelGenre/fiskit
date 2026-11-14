package com.invoicing.infrastructure.config;

import com.invoicing.application.port.in.AdminToolsUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Every night in Argentina: deletes sign-ups that never verified nor came back, and ends granted plans
 * whose date passed. Both are idempotent, so several servers running it at once is harmless.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.housekeeping.enabled", havingValue = "true", matchIfMissing = true)
public class ScheduledHousekeeping {

    private final AdminToolsUseCase tools;

    public ScheduledHousekeeping(AdminToolsUseCase tools) {
        this.tools = tools;
    }

    @Scheduled(cron = "0 30 4 * * *", zone = "America/Argentina/Buenos_Aires")
    void houseKeep() {
        tools.houseKeep();
    }
}
