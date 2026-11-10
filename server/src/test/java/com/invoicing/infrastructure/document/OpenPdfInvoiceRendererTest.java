package com.invoicing.infrastructure.document;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.AssociatedVoucher;
import com.invoicing.domain.invoice.DocumentKind;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.InvoiceConcept;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.InvoiceStatus;
import com.invoicing.domain.invoice.IssuerProfile;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.PrintableInvoice;
import com.invoicing.domain.invoice.Receiver;
import com.invoicing.domain.invoice.ServicePeriod;
import com.invoicing.domain.invoice.VatLine;
import com.invoicing.domain.invoice.VatRateKind;
import com.invoicing.domain.invoice.VoucherKind;
import com.invoicing.support.TestInvoices;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OpenPdfInvoiceRendererTest {

    private static final long ISSUER = 20123456786L;
    private static final IssuerProfile PROFILE = new IssuerProfile("PEREZ JUAN", "FisKit", "Calle 123, Paraná",
            IssuerProfile.VatCondition.MONOTRIBUTO, "20123456786", LocalDate.of(2026, 11, 1));

    private final OpenPdfInvoiceRenderer renderer = new OpenPdfInvoiceRenderer("FisKit");

    @Test
    void invoiceCShowsTheTaxAuthorityLayoutAndCaeWithoutWatermarkInLive() throws Exception {
        String text = PdfText.of(renderer.render(invoiceC(Environment.LIVE, null)));

        assertThat(text).contains("ORIGINAL", "FACTURA", "COD. 011", "00001", "00000042", "10/11/2026",
                "20-12345678-6", "Responsable Monotributo", "PEREZ JUAN", "Calle 123, Paraná",
                "Consumidor Final", "Productos", "$ 1.500,00", "Importe Total", "CAE N°", "86451974488206",
                "17/11/2026", "Comprobante Autorizado", "Generado con FisKit");
        assertThat(text).doesNotContain("SIN VALIDEZ FISCAL", "IVA Contenido");
    }

    @Test
    void testVouchersSayTheyHaveNoFiscalValue() throws Exception {
        assertThat(PdfText.of(renderer.render(invoiceC(Environment.TEST, null)))).contains("SIN VALIDEZ FISCAL");
    }

    @Test
    void itemsReceiverAndNotesComeFromTheDetails() throws Exception {
        PrintDetails details = new PrintDetails("Juan Pérez", "San Martín 50", "juan@example.com",
                List.of(new PrintDetails.LineItem("Plan mensual", new BigDecimal("2"), new BigDecimal("750"))),
                "Pedido 8812");

        String text = PdfText.of(renderer.render(invoiceC(Environment.LIVE, details)));

        assertThat(text).contains("Juan Pérez", "San Martín 50", "Plan mensual", "$ 750,00", "$ 1.500,00",
                "Pedido 8812");
    }

    @Test
    void invoiceAItemizesTheVatAndInvoiceBShowsTheVatIncluded() throws Exception {
        String textA = PdfText.of(renderer.render(new PrintableInvoice(Environment.LIVE, ISSUER, null,
                authorized(VoucherKind.INVOICE_A, 1), TestInvoices.invoiceA(), null)));
        assertThat(textA).contains("COD. 001", "Importe Neto Gravado", "IVA 21%", "$ 21,00", "$ 121,00",
                "CUIT: 20-11111111-2", "IVA Responsable Inscripto");

        InvoiceData b = new InvoiceData(1, VoucherKind.INVOICE_B, InvoiceConcept.SERVICES, LocalDate.of(2026, 11, 10),
                new Receiver(DocumentKind.DNI, 30111222, 5),
                new Amounts(new BigDecimal("12100"), null, new BigDecimal("10000"), null, null, new BigDecimal("2100")),
                List.of(new VatLine(VatRateKind.VAT_21, new BigDecimal("10000"), new BigDecimal("2100"))),
                new ServicePeriod(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 10)),
                null, List.of());
        String textB = PdfText.of(renderer.render(new PrintableInvoice(Environment.LIVE, ISSUER, PROFILE,
                authorized(VoucherKind.INVOICE_B, 7), b, null)));
        assertThat(textB).contains("COD. 006", "DNI: 30111222", "Período Facturado Desde", "01/11/2026",
                "30/11/2026", "10/12/2026", "Servicios", "IVA Contenido", "$ 2.100,00", "$ 12.100,00");
    }

    @Test
    void creditNoteNamesTheVoucherItCancels() throws Exception {
        InvoiceData note = new InvoiceData(1, VoucherKind.CREDIT_NOTE_C, InvoiceConcept.PRODUCTS,
                LocalDate.of(2026, 11, 10), new Receiver(DocumentKind.FINAL_CONSUMER, 0, 5),
                new Amounts(new BigDecimal("100"), null, new BigDecimal("100"), null, null, null), List.of(), null,
                null, List.of(new AssociatedVoucher(VoucherKind.INVOICE_C, 1, 1, null, LocalDate.of(2026, 11, 10))));

        String text = PdfText.of(renderer.render(new PrintableInvoice(Environment.LIVE, ISSUER, PROFILE,
                authorized(VoucherKind.CREDIT_NOTE_C, 1), note, null)));

        assertThat(text).contains("NOTA DE CRÉDITO", "COD. 013", "Comprobante asociado: Factura C 00001-00000001");
    }

    @Test
    void theQrFollowsTheTaxAuthoritySpecification() {
        String url = VoucherQr.url(invoiceC(Environment.LIVE, null));

        assertThat(url).startsWith("https://www.afip.gob.ar/fe/qr/?p=");
        String json = new String(Base64.getDecoder().decode(url.substring(url.indexOf("p=") + 2)),
                StandardCharsets.UTF_8);
        assertThat(json).isEqualTo("{\"ver\":1,\"fecha\":\"2026-11-10\",\"cuit\":20123456786,\"ptoVta\":1,"
                + "\"tipoCmp\":11,\"nroCmp\":42,\"importe\":1500.00,\"moneda\":\"PES\",\"ctz\":1,"
                + "\"tipoDocRec\":99,\"nroDocRec\":0,\"tipoCodAut\":\"E\",\"codAut\":86451974488206}");
    }

    private static PrintableInvoice invoiceC(Environment environment, PrintDetails details) {
        InvoiceData data = new InvoiceData(1, VoucherKind.INVOICE_C, InvoiceConcept.PRODUCTS,
                LocalDate.of(2026, 11, 10), new Receiver(DocumentKind.FINAL_CONSUMER, 0, 5),
                new Amounts(new BigDecimal("1500"), null, new BigDecimal("1500"), null, null, null), List.of(), null,
                null, List.of());
        return new PrintableInvoice(environment, ISSUER, PROFILE, authorized(VoucherKind.INVOICE_C, 42), data,
                details);
    }

    private static Invoice authorized(VoucherKind type, long number) {
        return new Invoice(UUID.randomUUID(), InvoiceStatus.AUTHORIZED, 1, type, number, "86451974488206",
                LocalDate.of(2026, 11, 17), List.of(), List.of());
    }
}
