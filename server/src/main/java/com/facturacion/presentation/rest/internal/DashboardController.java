package com.facturacion.presentation.rest.internal;

import com.facturacion.application.command.SesionPanel;
import com.facturacion.application.port.in.ConsultarPanelUseCase;
import com.facturacion.presentation.rest.internal.InternalDtos.EventResponse;
import com.facturacion.presentation.rest.internal.InternalDtos.SummaryResponse;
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

    private final ConsultarPanelUseCase panel;

    public DashboardController(ConsultarPanelUseCase panel) {
        this.panel = panel;
    }

    @GetMapping("/summary")
    public SummaryResponse resumen(
            @AuthenticationPrincipal SesionPanel sesion,
            @RequestParam(name = "environment", defaultValue = "live") String environment) {
        return SummaryResponse.desde(panel.resumen(sesion, InternalDtos.ambiente(environment)));
    }

    @GetMapping("/events")
    public List<EventResponse> eventos(
            @AuthenticationPrincipal SesionPanel sesion,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestParam(name = "limit", defaultValue = "50") int limite) {
        return panel.eventos(sesion, InternalDtos.ambiente(environment), limite).stream()
                .map(EventResponse::desde)
                .toList();
    }
}
