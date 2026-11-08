package com.invoicing.presentation.rest.internal;

import com.invoicing.application.command.DashboardSession;
import com.invoicing.application.port.in.DashboardQueryUseCase;
import com.invoicing.presentation.rest.internal.InternalDtos.EventResponse;
import com.invoicing.presentation.rest.internal.InternalDtos.SummaryResponse;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/internal/dashboard", produces = MediaType.APPLICATION_JSON_VALUE)
public class DashboardController {

    private final DashboardQueryUseCase dashboard;

    public DashboardController(DashboardQueryUseCase dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping("/summary")
    public SummaryResponse summary(
            @AuthenticationPrincipal DashboardSession session,
            @RequestParam(name = "environment", defaultValue = "live") String environment) {
        return SummaryResponse.from(dashboard.summary(session, InternalDtos.parseEnvironment(environment)));
    }

    @GetMapping("/events")
    public List<EventResponse> events(
            @AuthenticationPrincipal DashboardSession session,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestParam(name = "limit", defaultValue = "50") int limit) {
        return dashboard.events(session, InternalDtos.parseEnvironment(environment), limit).stream()
                .map(EventResponse::from)
                .toList();
    }
}
