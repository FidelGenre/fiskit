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

    /** @param page from 0 */
    @GetMapping("/invoices")
    public InternalDtos.InvoicePageResponse invoices(
            @AuthenticationPrincipal DashboardSession session,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "from", required = false) java.time.LocalDate from,
            @RequestParam(name = "to", required = false) java.time.LocalDate to,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "collection", required = false) String collection) {
        return InternalDtos.InvoicePageResponse.from(dashboard.invoices(session,
                InternalDtos.parseEnvironment(environment),
                new com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceFilter(query, status, from, to, page,
                        collection)));
    }

    /** Customers invoiced before, for the contacts book and the new invoice form. */
    @GetMapping("/customers")
    public List<InternalDtos.CustomerResponse> customers(
            @AuthenticationPrincipal DashboardSession session,
            @RequestParam(name = "environment", defaultValue = "live") String environment,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "limit", defaultValue = "50") int limit) {
        return dashboard.customers(session, InternalDtos.parseEnvironment(environment), query, limit).stream()
                .map(InternalDtos.CustomerResponse::from)
                .toList();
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
