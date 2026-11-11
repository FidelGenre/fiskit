package com.invoicing.infrastructure.config;

import com.invoicing.application.usecase.PlatformMonitorService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Alerts to the platform owner every few minutes, and the summary every morning in Argentina. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.monitoring.enabled", havingValue = "true", matchIfMissing = true)
public class ScheduledMonitoring {

    private final PlatformMonitorService monitor;

    public ScheduledMonitoring(PlatformMonitorService monitor) {
        this.monitor = monitor;
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT3M")
    void checkAlerts() {
        monitor.checkAlerts();
    }

    @Scheduled(cron = "0 0 9 * * *", zone = "America/Argentina/Buenos_Aires")
    void dailySummary() {
        monitor.sendDailySummary();
    }
}
