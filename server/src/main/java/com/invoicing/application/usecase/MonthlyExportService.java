package com.invoicing.application.usecase;

import com.invoicing.application.command.TenantContext;
import com.invoicing.application.port.in.DashboardQueryUseCase.InvoiceRow;
import com.invoicing.application.port.in.InvalidDataException;
import com.invoicing.application.port.in.InvoiceDocumentUseCase;
import com.invoicing.application.port.in.MonthlyExportUseCase;
import com.invoicing.application.port.out.DashboardRepository;
import com.invoicing.application.port.out.DashboardRepository.InvoiceSearch;
import com.invoicing.application.port.out.InvoiceRepository;
import com.invoicing.application.port.out.InvoiceRepository.StoredInvoice;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.Receiver;
import com.invoicing.domain.message.Message;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class MonthlyExportService implements MonthlyExportUseCase {

    static final String CSV_NAME = "comprobantes.csv";
    private static final int PAGE = 500;
    /** Semicolons and decimal commas: what a spreadsheet set to Spanish (Argentina) opens without asking. */
    static final String HEADER = String.join(";", "Fecha", "Comprobante", "Letra", "Punto de venta", "Número",
            "Tipo de documento", "Documento", "Receptor", "Moneda", "Neto gravado", "No gravado", "Exento", "IVA",
            "Otros tributos", "Total", "CAE", "Vencimiento CAE", "Archivo");

    private final DashboardRepository dashboard;
    private final InvoiceRepository invoices;
    private final InvoiceDocumentUseCase documents;

    public MonthlyExportService(DashboardRepository dashboard, InvoiceRepository invoices,
            InvoiceDocumentUseCase documents) {
        this.dashboard = dashboard;
        this.invoices = invoices;
        this.documents = documents;
    }

    @Override
    public Export export(TenantContext context, YearMonth month) {
        List<InvoiceRow> rows = authorizedIn(context, month);
        return new Export() {
            @Override
            public String fileName() {
                return "comprobantes-" + month + ".zip";
            }

            @Override
            public int vouchers() {
                return rows.size();
            }

            @Override
            public void writeTo(OutputStream out) throws IOException {
                write(context, rows, out);
            }
        };
    }

    private void write(TenantContext context, List<InvoiceRow> rows, OutputStream out) throws IOException {
        StringBuilder csv = new StringBuilder("﻿").append(HEADER).append("\r\n");
        ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
        for (InvoiceRow row : rows) {
            StoredInvoice stored = invoices.findStored(context, row.id()).orElse(null);
            if (stored == null) {
                continue;
            }
            InvoiceDocumentUseCase.Document pdf = documents.pdf(context, row.id());
            zip.putNextEntry(new ZipEntry(pdf.fileName()));
            zip.write(pdf.content());
            zip.closeEntry();
            csv.append(line(stored, pdf.fileName())).append("\r\n");
        }
        zip.putNextEntry(new ZipEntry(CSV_NAME));
        zip.write(csv.toString().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
        zip.finish();
        zip.flush();
    }

    /** Oldest first, as an accountant reads them. */
    private List<InvoiceRow> authorizedIn(TenantContext context, YearMonth month) {
        InvoiceSearch search = new InvoiceSearch(null, null, null, List.of("AUTHORIZED"), month.atDay(1),
                month.atEndOfMonth());
        List<InvoiceRow> rows = new ArrayList<>();
        for (int offset = 0; ; offset += PAGE) {
            List<InvoiceRow> page = dashboard.invoices(context.tenantId(), context.environment(), search, offset, PAGE);
            rows.addAll(page);
            if (rows.size() > MAX_VOUCHERS) {
                throw new InvalidDataException("month", Message.of("export.tooMany", MAX_VOUCHERS));
            }
            if (page.size() < PAGE) {
                break;
            }
        }
        rows.sort(Comparator.comparing(InvoiceRow::date)
                .thenComparing(InvoiceRow::voucherType)
                .thenComparingInt(InvoiceRow::pointOfSale)
                .thenComparingLong(row -> row.number() == null ? 0 : row.number()));
        return rows;
    }

    static String line(StoredInvoice stored, String file) {
        Invoice invoice = stored.invoice();
        Amounts amounts = stored.data().amounts();
        Receiver receiver = stored.data().receiver();
        String type = invoice.type().name();
        String kind = type.startsWith("CREDIT_NOTE") ? "Nota de crédito"
                : type.startsWith("DEBIT_NOTE") ? "Nota de débito" : "Factura";
        String documentType = switch (receiver.documentType()) {
            case CUIT -> "CUIT";
            case CUIL -> "CUIL";
            case DNI -> "DNI";
            case FINAL_CONSUMER -> "Consumidor final";
        };
        String document = receiver.documentNumber() == 0 ? "" : String.valueOf(receiver.documentNumber());
        return String.join(";",
                stored.data().date().toString(),
                kind,
                type.substring(type.length() - 1),
                String.valueOf(invoice.pointOfSale()),
                String.valueOf(invoice.number()),
                documentType,
                document,
                text(stored.details() == null ? null : stored.details().receiverName()),
                stored.data().currency().code(),
                money(amounts.net()),
                money(amounts.untaxed()),
                money(amounts.exempt()),
                money(amounts.vat()),
                money(amounts.otherTaxes()),
                money(amounts.total()),
                invoice.cae(),
                invoice.caeDueDate() == null ? "" : invoice.caeDueDate().toString(),
                file);
    }

    /** 1234.5 → 1234,50, without thousands separators so spreadsheets read it as a number. */
    static String money(BigDecimal value) {
        return value == null ? "" : value.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    /**
     * Quotes the field if needed. A leading =, +, - or @ is neutralized so a customer name cannot run as a
     * formula when the accountant opens the file.
     */
    static String text(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String clean = value.replace('\r', ' ').replace('\n', ' ').strip();
        if ("=+-@".indexOf(clean.charAt(0)) >= 0) {
            clean = "'" + clean;
        }
        if (clean.contains(";") || clean.contains("\"")) {
            clean = "\"" + clean.replace("\"", "\"\"") + "\"";
        }
        return clean;
    }
}
