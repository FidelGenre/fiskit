package com.invoicing.application.port.out;

import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow;
import java.time.LocalDate;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceEvent;
import com.invoicing.domain.certificate.Environment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read-only queries for the dashboard. */
public interface DashboardRepository {

    /** Invoices created in [from, until), grouped by result. */
    Count count(UUID tenantId, Environment environment, Instant from, Instant until);

    List<InvoiceEvent> recentEvents(UUID tenantId, Environment environment, int limit);

    /** Invoices matching the search, newest first; at most {@code limit}, skipping {@code offset}. */
    List<InvoiceRow> invoices(UUID tenantId, Environment environment, InvoiceSearch search, int offset, int limit);

    /** @param query lowercase part of the name or digits of the document; null for all */
    List<com.invoicing.application.port.in.DashboardQueryUseCase.Customer> customers(UUID tenantId,
            Environment environment, String query, int limit);

    record Count(long authorized, long rejected, long inProgress) {
    }

    /**
     * Parsed filter. Null fields do not filter.
     *
     * @param number voucher number, or a receiver document with the same digits
     * @param statuses database statuses
     * @param collection unpaid, overdue or paid; null for every invoice
     * @param today in Argentina, to know which unpaid ones are overdue
     */
    record InvoiceSearch(Long number, Integer pointOfSale, String cae, List<String> statuses, LocalDate from,
            LocalDate to, String collection, LocalDate today) {

        public InvoiceSearch(Long number, Integer pointOfSale, String cae, List<String> statuses, LocalDate from,
                LocalDate to) {
            this(number, pointOfSale, cae, statuses, from, to, null, null);
        }
    }
}
