package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceDocumentUseCase;
import com.invoicing.application.port.in.MonthlyExportUseCase;
import com.invoicing.application.port.out.DashboardRepository;
import com.invoicing.application.port.out.DashboardRepository.InvoiceSearch;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.support.TestInvoices;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MonthlyExportServiceTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final TenantContext LIVE = new TenantContext(TENANT, Environment.LIVE);
    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);

    private final DashboardRepository dashboard = mock(DashboardRepository.class);
    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final InvoiceDocumentUseCase documents = mock(InvoiceDocumentUseCase.class);
    private final MonthlyExportService service = new MonthlyExportService(dashboard, invoices, documents);

    @Test
    void theZipHasEachAuthorizedVoucherOfTheMonthAndASpreadsheetOldestFirst() throws Exception {
        UUID later = voucher(LocalDate.of(2026, 11, 20), 8L, "=cmd()");
        UUID earlier = voucher(LocalDate.of(2026, 11, 3), 7L, "Ana; Pérez");
        when(dashboard.invoices(eq(TENANT), eq(Environment.LIVE), any(), eq(0), anyInt()))
                .thenReturn(List.of(row(later, LocalDate.of(2026, 11, 20), 8L), row(earlier, LocalDate.of(2026, 11, 3), 7L)));

        MonthlyExportUseCase.Export export = service.export(LIVE, NOVEMBER);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        export.writeTo(out);

        assertThat(export.fileName()).isEqualTo("comprobantes-2026-11.zip");
        assertThat(export.vouchers()).isEqualTo(2);
        Map<String, byte[]> files = unzip(out.toByteArray());
        assertThat(files.keySet()).containsExactly("factura-a-0001-00000007.pdf", "factura-a-0001-00000008.pdf",
                "comprobantes.csv");
        String[] lines = new String(files.get("comprobantes.csv"), StandardCharsets.UTF_8).split("\r\n");
        assertThat(lines[0]).startsWith("﻿Fecha;Comprobante;Letra");
        assertThat(lines[1]).isEqualTo("2026-11-03;Factura;A;1;7;CUIT;20111111112;\"Ana; Pérez\";PES;100,00;0,00;"
                + "0,00;21,00;0,00;121,00;76451234567890;2026-11-30;factura-a-0001-00000007.pdf");
        // A name that starts like a formula does not run when the spreadsheet opens
        assertThat(lines[2]).contains(";'=cmd();");

        ArgumentCaptor<InvoiceSearch> search = ArgumentCaptor.forClass(InvoiceSearch.class);
        verify(dashboard).invoices(eq(TENANT), eq(Environment.LIVE), search.capture(), eq(0), anyInt());
        assertThat(search.getValue().statuses()).containsExactly("AUTHORIZED");
        assertThat(search.getValue().from()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(search.getValue().to()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void anEmptyMonthStillHasTheSpreadsheetWithItsHeader() throws Exception {
        when(dashboard.invoices(any(), any(), any(), anyInt(), anyInt())).thenReturn(List.of());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        service.export(LIVE, NOVEMBER).writeTo(out);

        Map<String, byte[]> files = unzip(out.toByteArray());
        assertThat(files.keySet()).containsExactly("comprobantes.csv");
        assertThat(new String(files.get("comprobantes.csv"), StandardCharsets.UTF_8).split("\r\n")).hasSize(1);
    }

    @Test
    void tooManyVouchersAreRefusedBeforeRenderingAny() {
        List<InvoiceRow> page = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            page.add(row(UUID.randomUUID(), LocalDate.of(2026, 11, 1), (long) i));
        }
        when(dashboard.invoices(any(), any(), any(), anyInt(), anyInt())).thenReturn(page);

        assertThatThrownBy(() -> service.export(LIVE, NOVEMBER)).isInstanceOf(InvalidDataException.class);
        verify(documents, never()).pdf(any(), any());
    }

    private UUID voucher(LocalDate date, long number, String receiverName) {
        UUID id = UUID.randomUUID();
        Invoice invoice = new Invoice(id, InvoiceStatus.AUTHORIZED, 1, VoucherKind.INVOICE_A, number,
                "76451234567890", LocalDate.of(2026, 11, 30), List.of(), List.of());
        var base = TestInvoices.invoiceA();
        var data = new com.invoicing.domain.invoice.InvoiceData(base.pointOfSale(), base.type(), base.concept(), date,
                base.receiver(), base.amounts(), base.vatBreakdown(), null, null, List.of());
        when(invoices.findStored(LIVE, id)).thenReturn(Optional.of(new StoredInvoice(invoice, UUID.randomUUID(), data,
                new PrintDetails(receiverName, null, null, List.of(), null))));
        when(documents.pdf(LIVE, id)).thenReturn(new InvoiceDocumentUseCase.Document(
                InvoiceDocumentService.fileName(invoice), "%PDF".getBytes(StandardCharsets.US_ASCII)));
        return id;
    }

    private static InvoiceRow row(UUID id, LocalDate date, long number) {
        return new InvoiceRow(id, Instant.now(), date, 1, VoucherKind.INVOICE_A, number, "authorized",
                DocumentKind.CUIT, TestInvoices.RECEIVER_CUIT, new BigDecimal("121.00"), "PES", "76451234567890",
                LocalDate.of(2026, 11, 30), null);
    }

    private static Map<String, byte[]> unzip(byte[] zip) throws Exception {
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
                files.put(entry.getName(), in.readAllBytes());
            }
        }
        return files;
    }
}
