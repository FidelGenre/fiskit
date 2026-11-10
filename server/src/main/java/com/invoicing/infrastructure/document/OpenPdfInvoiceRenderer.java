package com.invoicing.infrastructure.document;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.invoicing.application.port.out.InvoicePdfPort;
import com.invoicing.domain.certificate.Environment;
import com.invoicing.domain.invoice.AssociatedVoucher;
import com.invoicing.domain.invoice.Amounts;
import com.invoicing.domain.invoice.InvoiceData;
import com.invoicing.domain.invoice.Invoice;
import com.invoicing.domain.invoice.IssuerProfile;
import com.invoicing.domain.invoice.IssuerProfile.VatCondition;
import com.invoicing.domain.invoice.PrintDetails;
import com.invoicing.domain.invoice.PrintDetails.LineItem;
import com.invoicing.domain.invoice.PrintableInvoice;
import com.invoicing.domain.invoice.Receiver;
import com.invoicing.domain.invoice.VatLine;
import com.invoicing.domain.invoice.VoucherKind;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The printed voucher in the layout the tax authority uses: issuer and voucher header with the letter in
 * the middle, receiver, lines, totals, and the QR code with the CAE at the bottom. Always in Spanish, the
 * language of the voucher.
 */
@Component
public class OpenPdfInvoiceRenderer implements InvoicePdfPort {

    private static final Color INK = new Color(0x11, 0x11, 0x11);
    private static final Color MUTED = new Color(0x55, 0x55, 0x55);
    private static final Color LINE = new Color(0x99, 0x99, 0x99);
    private static final Color SHADE = new Color(0xEE, 0xEE, 0xEE);
    private static final Color WATERMARK = new Color(0xE4, 0xE4, 0xE4);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Receiver VAT conditions (RG 5616, FEParamGetCondicionIvaReceptor). */
    private static final Map<Integer, String> RECEIVER_VAT = Map.ofEntries(
            Map.entry(1, "IVA Responsable Inscripto"),
            Map.entry(4, "IVA Sujeto Exento"),
            Map.entry(5, "Consumidor Final"),
            Map.entry(6, "Responsable Monotributo"),
            Map.entry(7, "Sujeto No Categorizado"),
            Map.entry(8, "Proveedor del Exterior"),
            Map.entry(9, "Cliente del Exterior"),
            Map.entry(10, "IVA Liberado - Ley N° 19.640"),
            Map.entry(13, "Monotributista Social"),
            Map.entry(15, "IVA No Alcanzado"),
            Map.entry(16, "Monotributo Trabajador Independiente Promovido"));

    private final String productName;

    public OpenPdfInvoiceRenderer(@Value("${app.product-name:}") String productName) {
        this.productName = productName;
    }

    @Override
    public byte[] render(PrintableInvoice printable) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 32, 32, 32, 32);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.addTitle(title(printable.invoice()));
            document.addCreator(productName);
            document.open();
            if (printable.environment() == Environment.TEST) {
                watermark(writer);
            }
            document.add(copyLabel());
            document.add(header(printable));
            if (printable.data().servicePeriod() != null) {
                document.add(servicePeriod(printable.data()));
            }
            document.add(receiver(printable));
            document.add(lines(printable));
            if (printable.details().notes() != null) {
                document.add(notes(printable.details().notes()));
            }
            document.add(totals(printable));
            document.add(authorization(printable, writer));
            document.close();
        } catch (DocumentException | IOException e) {
            throw new IllegalStateException("Could not render the voucher " + printable.invoice().id(), e);
        }
        return out.toByteArray();
    }

    // ---- Sections ----

    private PdfPTable copyLabel() {
        PdfPTable table = table(new float[] {1});
        PdfPCell cell = cell(new Phrase("ORIGINAL", font(10, Font.BOLD, INK)), Element.ALIGN_CENTER);
        cell.setBorder(Rectangle.BOX);
        cell.setPadding(4);
        table.addCell(cell);
        return table;
    }

    private PdfPTable header(PrintableInvoice printable) {
        Invoice invoice = printable.invoice();
        InvoiceData data = printable.data();
        IssuerProfile profile = printable.profile();
        VatCondition vatCondition = profile == null ? VatCondition.guessFor(invoice.type()) : profile.vatCondition();

        PdfPTable table = table(new float[] {44, 12, 44});

        // Issuer
        PdfPCell issuer = boxed();
        String display = profile == null ? formatCuit(printable.issuerCuit())
                : profile.tradeName() != null ? profile.tradeName() : profile.legalName();
        Paragraph name = new Paragraph(display, font(15, Font.BOLD, INK));
        name.setSpacingAfter(8);
        issuer.addElement(name);
        if (profile != null) {
            issuer.addElement(field("Razón Social: ", profile.legalName()));
            issuer.addElement(field("Domicilio Comercial: ", profile.address()));
        }
        issuer.addElement(field("Condición frente al IVA: ", vatCondition.label()));
        table.addCell(issuer);

        // Letter
        PdfPCell letter = boxed();
        letter.setHorizontalAlignment(Element.ALIGN_CENTER);
        Paragraph big = new Paragraph(String.valueOf(letterOf(invoice.type())), font(26, Font.BOLD, INK));
        big.setAlignment(Element.ALIGN_CENTER);
        letter.addElement(big);
        Paragraph code = new Paragraph(String.format(Locale.ROOT, "COD. %03d", invoice.type().code()),
                font(7, Font.BOLD, INK));
        code.setAlignment(Element.ALIGN_CENTER);
        letter.addElement(code);
        table.addCell(letter);

        // Voucher
        PdfPCell voucher = boxed();
        Paragraph kind = new Paragraph(kindName(invoice.type()).toUpperCase(Locale.ROOT), font(15, Font.BOLD, INK));
        kind.setSpacingAfter(8);
        voucher.addElement(kind);
        Paragraph numbers = new Paragraph();
        numbers.add(new Chunk("Punto de Venta: ", font(9, Font.BOLD, INK)));
        numbers.add(new Chunk(String.format(Locale.ROOT, "%05d", invoice.pointOfSale()), font(9, Font.NORMAL, INK)));
        numbers.add(new Chunk("     Comp. Nro: ", font(9, Font.BOLD, INK)));
        numbers.add(new Chunk(String.format(Locale.ROOT, "%08d", invoice.number()), font(9, Font.NORMAL, INK)));
        voucher.addElement(numbers);
        voucher.addElement(field("Fecha de Emisión: ", date(data.date())));
        voucher.addElement(field("CUIT: ", formatCuit(printable.issuerCuit())));
        if (profile != null && profile.grossIncome() != null) {
            voucher.addElement(field("Ingresos Brutos: ", profile.grossIncome()));
        }
        if (profile != null && profile.activityStart() != null) {
            voucher.addElement(field("Fecha de Inicio de Actividades: ", date(profile.activityStart())));
        }
        table.addCell(voucher);
        return table;
    }

    private PdfPTable servicePeriod(InvoiceData data) {
        PdfPTable table = table(new float[] {1});
        PdfPCell cell = boxed();
        Paragraph line = new Paragraph();
        line.add(new Chunk("Período Facturado Desde: ", font(9, Font.BOLD, INK)));
        line.add(new Chunk(date(data.servicePeriod().from()), font(9, Font.NORMAL, INK)));
        line.add(new Chunk("     Hasta: ", font(9, Font.BOLD, INK)));
        line.add(new Chunk(date(data.servicePeriod().until()), font(9, Font.NORMAL, INK)));
        line.add(new Chunk("     Fecha de Vto. para el pago: ", font(9, Font.BOLD, INK)));
        line.add(new Chunk(date(data.servicePeriod().paymentDueDate()), font(9, Font.NORMAL, INK)));
        cell.addElement(line);
        table.addCell(cell);
        return table;
    }

    private PdfPTable receiver(PrintableInvoice printable) {
        Receiver receiver = printable.data().receiver();
        PrintDetails details = printable.details();
        PdfPTable table = table(new float[] {1});
        PdfPCell cell = boxed();
        switch (receiver.documentType()) {
            case CUIT -> cell.addElement(field("CUIT: ", formatCuit(receiver.documentNumber())));
            case CUIL -> cell.addElement(field("CUIL: ", formatCuit(receiver.documentNumber())));
            case DNI -> cell.addElement(field("DNI: ", Long.toString(receiver.documentNumber())));
            case FINAL_CONSUMER -> cell.addElement(field("Documento: ", "Sin identificar"));
        }
        if (details.receiverName() != null) {
            cell.addElement(field("Apellido y Nombre / Razón Social: ", details.receiverName()));
        }
        cell.addElement(field("Condición frente al IVA: ",
                RECEIVER_VAT.getOrDefault(receiver.vatConditionId(), "Código " + receiver.vatConditionId())));
        if (details.receiverAddress() != null) {
            cell.addElement(field("Domicilio: ", details.receiverAddress()));
        }
        for (AssociatedVoucher associated : printable.data().associatedVouchers()) {
            cell.addElement(field("Comprobante asociado: ", kindName(associated.type()) + " "
                    + letterOf(associated.type()) + " "
                    + String.format(Locale.ROOT, "%05d-%08d", associated.pointOfSale(), associated.number())
                    + (associated.date() == null ? "" : " del " + date(associated.date()))));
        }
        table.addCell(cell);
        return table;
    }

    private PdfPTable lines(PrintableInvoice printable) {
        PdfPTable table = table(new float[] {58, 12, 15, 15});
        table.setSpacingBefore(6);
        table.setHeaderRows(1);
        for (String title : List.of("Producto / Servicio", "Cantidad", "Precio Unit.", "Subtotal")) {
            PdfPCell head = cell(new Phrase(title, font(8, Font.BOLD, INK)),
                    title.startsWith("Producto") ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            head.setBackgroundColor(SHADE);
            head.setBorder(Rectangle.BOX);
            head.setBorderColor(LINE);
            head.setPadding(5);
            table.addCell(head);
        }
        String currency = currencySymbol(printable.data());
        List<LineItem> items = printable.details().items();
        if (items.isEmpty()) {
            items = List.of(new LineItem(conceptName(printable.data()), BigDecimal.ONE, linesTotal(printable)));
        }
        for (LineItem item : items) {
            table.addCell(line(item.description(), Element.ALIGN_LEFT));
            table.addCell(line(quantity(item.quantity()), Element.ALIGN_RIGHT));
            table.addCell(line(currency + money(item.unitPrice()), Element.ALIGN_RIGHT));
            table.addCell(line(currency + money(item.subtotal()), Element.ALIGN_RIGHT));
        }
        return table;
    }

    private Paragraph notes(String notes) {
        Paragraph paragraph = new Paragraph();
        paragraph.setSpacingBefore(6);
        paragraph.add(new Chunk("Observaciones: ", font(8, Font.BOLD, INK)));
        paragraph.add(new Chunk(notes, font(8, Font.NORMAL, INK)));
        return paragraph;
    }

    private PdfPTable totals(PrintableInvoice printable) {
        InvoiceData data = printable.data();
        Amounts amounts = data.amounts();
        String currency = currencySymbol(data);
        VoucherKind type = printable.invoice().type();

        PdfPTable rows = table(new float[] {65, 35});
        if (type.itemizesVat() && letterOf(type) == 'A') {
            total(rows, "Importe Neto Gravado: ", currency + money(amounts.net()), false);
            for (VatLine line : data.vatBreakdown()) {
                total(rows, "IVA " + percent(line.rate().percentage()) + ": ", currency + money(line.amount()), false);
            }
            if (amounts.untaxed().signum() > 0) {
                total(rows, "Importe No Gravado: ", currency + money(amounts.untaxed()), false);
            }
            if (amounts.exempt().signum() > 0) {
                total(rows, "Importe Exento: ", currency + money(amounts.exempt()), false);
            }
        } else {
            total(rows, "Subtotal: ", currency + money(amounts.total()), false);
        }
        total(rows, "Importe Total: ", currency + money(amounts.total()), true);
        if (!"PES".equals(data.currency().code())) {
            total(rows, "Tipo de cambio: ", data.currency().exchangeRate().stripTrailingZeros().toPlainString(), false);
        }

        PdfPTable table = table(new float[] {45, 55});
        table.setSpacingBefore(8);
        PdfPCell left = boxed();
        if (letterOf(type) == 'B') {
            // Consumer tax transparency regime (Law 27.743): VAT included in the price
            Paragraph title = new Paragraph("Régimen de Transparencia Fiscal al Consumidor (Ley 27.743)",
                    font(7.5f, Font.BOLD, INK));
            title.setSpacingAfter(3);
            left.addElement(title);
            left.addElement(field("IVA Contenido: ", currency + money(amounts.vat())));
        }
        table.addCell(left);
        PdfPCell right = boxed();
        right.addElement(rows);
        table.addCell(right);
        return table;
    }

    private PdfPTable authorization(PrintableInvoice printable, PdfWriter writer) throws DocumentException {
        Invoice invoice = printable.invoice();
        PdfPTable table = table(new float[] {22, 48, 30});
        table.setSpacingBefore(14);

        PdfPCell qr = new PdfPCell(qrImage(writer, VoucherQr.url(printable)), true);
        qr.setBorder(Rectangle.NO_BORDER);
        qr.setPadding(0);
        qr.setFixedHeight(100);
        table.addCell(qr);

        PdfPCell middle = cell(null, Element.ALIGN_LEFT);
        middle.setVerticalAlignment(Element.ALIGN_MIDDLE);
        middle.addElement(new Paragraph("Comprobante Autorizado", font(11, Font.BOLDITALIC, INK)));
        if (printable.environment() == Environment.TEST) {
            middle.addElement(new Paragraph("Comprobante de prueba (homologación): sin validez fiscal.",
                    font(8, Font.NORMAL, MUTED)));
        }
        if (productName != null && !productName.isBlank()) {
            middle.addElement(new Paragraph("Generado con " + productName, font(7, Font.NORMAL, MUTED)));
        }
        table.addCell(middle);

        PdfPCell right = cell(null, Element.ALIGN_RIGHT);
        right.setVerticalAlignment(Element.ALIGN_MIDDLE);
        Paragraph cae = field("CAE N°: ", invoice.cae());
        cae.setAlignment(Element.ALIGN_RIGHT);
        right.addElement(cae);
        Paragraph due = field("Fecha de Vto. de CAE: ", date(invoice.caeDueDate()));
        due.setAlignment(Element.ALIGN_RIGHT);
        right.addElement(due);
        table.addCell(right);
        return table;
    }

    private static void watermark(PdfWriter writer) throws DocumentException, IOException {
        PdfContentByte under = writer.getDirectContentUnder();
        BaseFont bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
        under.saveState();
        under.beginText();
        under.setFontAndSize(bold, 54);
        under.setColorFill(WATERMARK);
        under.showTextAligned(Element.ALIGN_CENTER, "SIN VALIDEZ FISCAL", PageSize.A4.getWidth() / 2,
                PageSize.A4.getHeight() / 2, 45);
        under.endText();
        under.restoreState();
    }

    /** The QR code drawn as vector squares, sharp at any zoom. */
    private static Image qrImage(PdfWriter writer, String content) throws DocumentException {
        BitMatrix matrix;
        try {
            matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 0));
        } catch (WriterException e) {
            throw new IllegalStateException("Could not build the QR code", e);
        }
        int size = matrix.getWidth();
        PdfTemplate template = writer.getDirectContent().createTemplate(size, size);
        template.setColorFill(Color.BLACK);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (matrix.get(x, y)) {
                    template.rectangle(x, size - 1 - y, 1, 1);
                }
            }
        }
        template.fill();
        return Image.getInstance(template);
    }

    // ---- Building blocks ----

    private static PdfPTable table(float[] widths) {
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        return table;
    }

    private static PdfPCell boxed() {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.BOX);
        cell.setBorderColor(LINE);
        cell.setPadding(8);
        cell.setPaddingTop(4);
        return cell;
    }

    private static PdfPCell cell(Phrase phrase, int alignment) {
        PdfPCell cell = phrase == null ? new PdfPCell() : new PdfPCell(phrase);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setHorizontalAlignment(alignment);
        return cell;
    }

    private static PdfPCell line(String text, int alignment) {
        PdfPCell cell = cell(new Phrase(text, font(8.5f, Font.NORMAL, INK)), alignment);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(SHADE);
        cell.setPadding(5);
        return cell;
    }

    private static void total(PdfPTable rows, String label, String value, boolean strong) {
        float size = strong ? 10.5f : 9;
        rows.addCell(cell(new Phrase(label, font(size, Font.BOLD, INK)), Element.ALIGN_RIGHT));
        rows.addCell(cell(new Phrase(value, font(size, strong ? Font.BOLD : Font.NORMAL, INK)), Element.ALIGN_RIGHT));
    }

    private static Paragraph field(String label, String value) {
        Paragraph paragraph = new Paragraph();
        paragraph.setLeading(12);
        paragraph.add(new Chunk(label, font(8.5f, Font.BOLD, INK)));
        paragraph.add(new Chunk(value == null ? "" : value, font(8.5f, Font.NORMAL, INK)));
        return paragraph;
    }

    private static Font font(float size, int style, Color color) {
        return new Font(Font.HELVETICA, size, style, color);
    }

    // ---- Formatting ----

    private static String title(Invoice invoice) {
        return kindName(invoice.type()) + " " + letterOf(invoice.type()) + " "
                + String.format(Locale.ROOT, "%05d-%08d", invoice.pointOfSale(), invoice.number());
    }

    static char letterOf(VoucherKind type) {
        String name = type.name();
        return name.charAt(name.length() - 1);
    }

    static String kindName(VoucherKind type) {
        String name = type.name();
        if (name.startsWith("CREDIT_NOTE")) {
            return "Nota de Crédito";
        }
        if (name.startsWith("DEBIT_NOTE")) {
            return "Nota de Débito";
        }
        return "Factura";
    }

    private static String conceptName(InvoiceData data) {
        return switch (data.concept()) {
            case PRODUCTS -> "Productos";
            case SERVICES -> "Servicios";
            case PRODUCTS_AND_SERVICES -> "Productos y servicios";
        };
    }

    /** Type A lines show prices without VAT; B and C, the final price. */
    private static BigDecimal linesTotal(PrintableInvoice printable) {
        Amounts amounts = printable.data().amounts();
        if (letterOf(printable.invoice().type()) == 'A') {
            return amounts.net().add(amounts.untaxed()).add(amounts.exempt());
        }
        return amounts.total();
    }

    private static String currencySymbol(InvoiceData data) {
        return switch (data.currency().code()) {
            case "PES" -> "$ ";
            case "DOL" -> "US$ ";
            default -> data.currency().code() + " ";
        };
    }

    static String formatCuit(long cuit) {
        String digits = String.format(Locale.ROOT, "%011d", cuit);
        return digits.substring(0, 2) + "-" + digits.substring(2, 10) + "-" + digits.substring(10);
    }

    static String money(BigDecimal value) {
        DecimalFormat format = new DecimalFormat("#,##0.00", argentine());
        return format.format(value);
    }

    private static String quantity(BigDecimal value) {
        DecimalFormat format = new DecimalFormat("#,##0.##", argentine());
        return format.format(value);
    }

    private static String percent(BigDecimal value) {
        return new DecimalFormat("0.##", argentine()).format(value) + "%";
    }

    private static DecimalFormatSymbols argentine() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setDecimalSeparator(',');
        symbols.setGroupingSeparator('.');
        return symbols;
    }

    private static String date(LocalDate value) {
        return value == null ? "" : DATE.format(value);
    }
}
