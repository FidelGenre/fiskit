package com.invoicing.application.usecase;

import com.invoicing.application.port.out.EmailOutboxPort.Attachment;
import com.invoicing.application.port.out.EmailOutboxPort.Email;
import com.invoicing.domain.billing.Plan;
import com.invoicing.domain.billing.Subscription;
import com.invoicing.domain.message.Message;
import com.invoicing.domain.message.Messages;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/**
 * Account emails, as HTML and plain text, in the person's language (texts in i18n/messages). The HTML is
 * simple (tables, inline styles) because many mail clients do not support modern CSS.
 */
public class EmailTemplates {

    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    private final String product;
    private final String dashboardUrl;

    /**
     * @param product visible product name (for example FisKit)
     * @param dashboardUrl public dashboard URL, without trailing slash; links point there
     */
    public EmailTemplates(String product, String dashboardUrl) {
        this.product = Objects.requireNonNull(product, "product");
        String url = Objects.requireNonNull(dashboardUrl, "dashboardUrl");
        this.dashboardUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    Email verification(String recipient, String name, String token, Locale locale) {
        return build(recipient, name, "email.verification", dashboardUrl + "/verify-email?token=" + token, locale);
    }

    Email reset(String recipient, String name, String token, Locale locale) {
        return build(recipient, name, "email.reset", dashboardUrl + "/reset-password?token=" + token, locale);
    }

    Email passwordChanged(String recipient, String name, Locale locale) {
        return build(recipient, name, "email.passwordChanged", dashboardUrl + "/login", locale);
    }

    /**
     * To the platform admin: a company connected by delegation, so ARCA may ask to accept it and to assign
     * the platform's certificate to the new CUIT. Always in Spanish: it is about ARCA screens.
     *
     * @param requester email of the person who connected it; empty if unknown
     */
    Email delegationRequested(String recipient, long cuit, String requester) {
        return build(recipient, product, "email.delegationRequested",
                "https://auth.afip.gob.ar/contribuyente_/login.xhtml",
                Message.of("email.delegationRequested.intro", cuit, requester.isBlank() ? "-" : requester),
                Locale.forLanguageTag("es"));
    }

    /**
     * To the platform admin: a message from the contact form, with replies going straight to the sender.
     * Always in Spanish, like the other admin emails. The message is shown as typed, escaped.
     */
    Email contactRequest(String recipient, String from, String message) {
        Locale language = Locale.forLanguageTag("es");
        String subject = Message.of("email.contactRequest.subject", from).in(language);
        String intro = Message.of("email.contactRequest.intro", from).in(language);
        String footer = Message.of("email.contactRequest.footer").in(language);
        String text = intro + "\n\n" + message + "\n\n" + footer;
        String html = """
                <!doctype html>
                <html lang="es"><body style="margin:0;background:#f4f4f5;font-family:Arial,Helvetica,sans-serif;color:#18181b">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="padding:32px 16px">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:560px;background:#ffffff;border-radius:8px;padding:32px">
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:16px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding:16px;background:#f4f4f5;border-radius:6px;white-space:pre-wrap">%s</td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a;padding-top:16px">%s</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(html(intro), html(message), html(footer));
        return new Email(recipient, subject, text, html, from, null);
    }

    /**
     * Warning that the CUIT used 80% (or all) of the month's live invoices.
     *
     * @param full the quota was reached; the free plan stopped issuing, paid plans bill the extra ones
     */
    Email quota(String recipient, String name, Subscription subscription, long used, boolean full, Locale locale) {
        String kind = !full ? "email.quotaWarning"
                : subscription.plan() == Plan.FREE ? "email.quotaReachedFree" : "email.quotaReachedPaid";
        return build(recipient, name, kind, dashboardUrl + "/dashboard",
                Message.of(kind + ".intro", used, subscription.monthlyQuota()), locale);
    }

    /**
     * The month closed with live invoices past the quota: what they cost and until when to pay them.
     *
     * @param period first day of the month
     */
    Email overage(String recipient, String name, LocalDate period, long extraInvoices, BigDecimal amount,
            Instant dueAt, Locale locale) {
        Locale language = Messages.supported(locale);
        boolean spanish = "es".equals(language.getLanguage());
        String month = period.format(DateTimeFormatter.ofPattern(spanish ? "MMMM 'de' yyyy" : "MMMM yyyy", language));
        NumberFormat number = NumberFormat.getIntegerInstance(spanish ? Locale.forLanguageTag("es-AR") : Locale.US);
        String total = (spanish ? "$ " : "ARS ") + number.format(amount.setScale(0, RoundingMode.CEILING));
        String due = dueAt.atZone(ARGENTINA).format(spanish
                ? DateTimeFormatter.ofPattern("d/M/yyyy")
                : DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US));
        return build(recipient, name, "email.overageDue", dashboardUrl + "/dashboard/billing",
                Message.of("email.overageDue.intro", month, number.format(extraInvoices), total, due), locale);
    }

    /**
     * A company's voucher for its customer, with the PDF attached. Always in Spanish, the language of the
     * voucher; it carries the company's name, not the product's, and replies go to the company.
     *
     * @param receiverName null if the invoice does not have it
     * @param replyTo the company's contact email; null to leave the platform's default
     */
    Email customerInvoice(String recipient, String issuerName, String receiverName, String voucher, String total,
            String cae, Attachment pdf, String replyTo) {
        String greeting = receiverName == null ? "Hola," : "Hola, " + receiverName + ":";
        String intro = issuerName + " te envía la " + voucher + " por " + total + ". La encontrás adjunta en PDF.";
        String footer = "Comprobante electrónico autorizado por ARCA, CAE " + cae + ". Enviado con " + product + ".";
        String text = greeting + "\n\n" + intro + "\n\n" + footer;
        String html = """
                <!doctype html>
                <html lang="es"><body style="margin:0;background:#f4f4f5;font-family:Arial,Helvetica,sans-serif;color:#18181b">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="padding:32px 16px">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:480px;background:#ffffff;border-radius:8px;padding:32px">
                <tr><td style="font-size:18px;font-weight:bold;padding-bottom:24px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:8px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:24px">%s</td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a">%s</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(html(issuerName), html(greeting), html(intro), html(footer));
        return new Email(recipient, voucher + " de " + issuerName, text, html, replyTo, pdf);
    }

    /**
     * A friendly reminder to the customer that an invoice is still unpaid, with the PDF attached.
     *
     * @param dueDate already formatted, for example 15/11/2026; null if there is no date
     */
    Email paymentReminder(String recipient, String issuerName, String receiverName, String voucher, String total,
            String dueDate, Attachment pdf, String replyTo) {
        String greeting = receiverName == null ? "Hola," : "Hola, " + receiverName + ":";
        String intro = "Te recordamos que la " + voucher + " de " + issuerName + " por " + total
                + (dueDate == null ? " sigue pendiente de pago." : ", con vencimiento el " + dueDate
                        + ", sigue pendiente de pago.")
                + " Te la volvemos a enviar adjunta en PDF.";
        String footer = "Si ya la pagaste, no hace falta que hagas nada y disculpá la molestia. Ante cualquier duda, "
                + "respondé este email. Enviado con " + product + ".";
        String text = greeting + "\n\n" + intro + "\n\n" + footer;
        String html = """
                <!doctype html>
                <html lang="es"><body style="margin:0;background:#f4f4f5;font-family:Arial,Helvetica,sans-serif;color:#18181b">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="padding:32px 16px">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:480px;background:#ffffff;border-radius:8px;padding:32px">
                <tr><td style="font-size:18px;font-weight:bold;padding-bottom:24px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:8px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:24px">%s</td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a">%s</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(html(issuerName), html(greeting), html(intro), html(footer));
        return new Email(recipient, "Recordatorio de pago: " + voucher + " de " + issuerName, text, html, replyTo,
                pdf);
    }

    /** A copy of an authorized live invoice for the company that issued it, with the PDF. */
    Email invoiceCopy(String recipient, String voucher, String total, String receiver, String cae, Attachment pdf) {
        return notice(recipient, "Copia: " + voucher + " por " + total,
                "Emitiste la " + voucher + " por " + total + " a " + receiver + ".",
                "CAE " + cae + ". El PDF va adjunto.", dashboardUrl + "/dashboard/invoices", "Ver tus facturas", pdf);
    }

    /** A live invoice that could not be issued: the company has to look at it. */
    Email invoiceFailed(String recipient, String voucher, String total, String reason) {
        return notice(recipient, "No se pudo emitir una " + voucher + " por " + total,
                "ARCA no autorizó la " + voucher + " por " + total + ".",
                "Motivo: " + reason, dashboardUrl + "/dashboard/invoices?status=rejected", "Ver el detalle", null);
    }

    /** Something on the platform needs the owner's attention now. */
    Email platformAlert(String recipient, String title, java.util.List<String> lines) {
        return adminNotice(recipient, "⚠ " + title, title, lines, dashboardUrl + "/admin/live", "Ver en vivo");
    }

    /** Yesterday's figures for the platform owner. */
    Email dailySummary(String recipient, LocalDate day,
            com.invoicing.application.port.in.PlatformAdminUseCase.PlatformHealth health,
            java.util.List<com.invoicing.application.port.in.PlatformAdminUseCase.ExpiringCertificate> expiring) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        lines.add(health.authorized() + " facturas reales autorizadas");
        lines.add((health.rejected() + health.failed()) + " rechazadas o fallidas");
        if (health.retrying() > 0) {
            lines.add(health.retrying() + " esperando reintento");
        }
        lines.add(health.newCompanies() + " empresas nuevas");
        lines.add(health.payments() + " cobros por $ " + health.collected().setScale(0, RoundingMode.HALF_UP));
        if (expiring.isEmpty()) {
            lines.add("Ningún certificado vence en los próximos 30 días");
        } else {
            DateTimeFormatter format = DateTimeFormatter.ofPattern("d/M/yyyy");
            for (var certificate : expiring) {
                lines.add("Certificado de " + certificate.companyName() + " ("
                        + ("LIVE".equals(certificate.environment()) ? "producción" : "homologación") + ") vence el "
                        + certificate.validUntil().atZone(ARGENTINA).format(format));
            }
        }
        String date = day.format(DateTimeFormatter.ofPattern("d/M/yyyy"));
        return adminNotice(recipient, "Resumen de " + product + " del " + date, "Resumen del " + date, lines,
                dashboardUrl + "/admin", "Abrir el admin");
    }

    private Email adminNotice(String recipient, String subject, String title, java.util.List<String> lines,
            String link, String action) {
        String text = title + "\n\n" + String.join("\n", lines) + "\n\n" + action + ": " + link;
        StringBuilder rows = new StringBuilder();
        for (String line : lines) {
            rows.append("<tr><td style=\"font-size:15px;line-height:22px;padding-bottom:6px\">")
                    .append(html(line)).append("</td></tr>");
        }
        String body = """
                <!doctype html>
                <html lang="es"><body style="margin:0;background:#f4f4f5;font-family:Arial,Helvetica,sans-serif;color:#18181b">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="padding:32px 16px">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:480px;background:#ffffff;border-radius:8px;padding:32px">
                <tr><td style="font-size:18px;font-weight:bold;padding-bottom:20px">%s</td></tr>
                %s
                <tr><td style="padding-top:18px"><a href="%s" style="display:inline-block;background:#18181b;color:#ffffff;text-decoration:none;font-size:15px;font-weight:bold;padding:12px 20px;border-radius:6px">%s</a></td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(html(title), rows, html(link), html(action));
        return new Email(recipient, subject, text, body);
    }

    /** Short notices to the company, in Spanish like its vouchers. */
    private Email notice(String recipient, String subject, String intro, String detail, String link, String action,
            Attachment attachment) {
        String footer = "Lo podés desactivar en " + product + " → Conectar con ARCA → Avisos por email.";
        String text = intro + "\n\n" + detail + "\n\n" + action + ": " + link + "\n\n" + footer;
        String html = """
                <!doctype html>
                <html lang="es"><body style="margin:0;background:#f4f4f5;font-family:Arial,Helvetica,sans-serif;color:#18181b">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="padding:32px 16px">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:480px;background:#ffffff;border-radius:8px;padding:32px">
                <tr><td style="font-size:18px;font-weight:bold;padding-bottom:24px"><img src="%s/brand/icon-dark.png" width="28" height="28" alt="" style="vertical-align:middle;border:0;margin-right:10px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:8px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:24px">%s</td></tr>
                <tr><td style="padding-bottom:24px"><a href="%s" style="display:inline-block;background:#18181b;color:#ffffff;text-decoration:none;font-size:15px;font-weight:bold;padding:12px 20px;border-radius:6px">%s</a></td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a">%s</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(html(dashboardUrl), html(product), html(intro), html(detail), html(link), html(action),
                html(footer));
        return new Email(recipient, subject, text, html, null, attachment);
    }

    private Email build(String recipient, String name, String kind, String link, Locale locale) {
        return build(recipient, name, kind, link, Message.of(kind + ".intro"), locale);
    }

    /** @param kind prefix of the subject, action and footer keys in i18n/messages */
    private Email build(String recipient, String name, String kind, String link, Message introMessage,
            Locale locale) {
        Locale language = Messages.supported(locale);
        String subject = Message.of(kind + ".subject", product).in(language);
        String intro = introMessage.in(language);
        String action = Message.of(kind + ".action").in(language);
        String footer = Message.of(kind + ".footer").in(language);
        String greeting = Message.of("email.greeting", name).in(language);
        String linkFallback = Message.of("email.linkFallback").in(language);
        String text = greeting + "\n\n" + intro + "\n\n" + action + ": " + link + "\n\n" + footer + "\n\n" + product;
        String html = """
                <!doctype html>
                <html lang="%s"><body style="margin:0;background:#f4f4f5;font-family:Arial,Helvetica,sans-serif;color:#18181b">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="padding:32px 16px">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:480px;background:#ffffff;border-radius:8px;padding:32px">
                <tr><td style="font-size:18px;font-weight:bold;padding-bottom:24px"><img src="%s/brand/icon-dark.png" width="28" height="28" alt="" style="vertical-align:middle;border:0;margin-right:10px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:8px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:24px">%s</td></tr>
                <tr><td style="padding-bottom:24px"><a href="%s" style="display:inline-block;background:#18181b;color:#ffffff;text-decoration:none;font-size:15px;font-weight:bold;padding:12px 20px;border-radius:6px">%s</a></td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a;padding-bottom:16px">%s<br><span style="word-break:break-all">%s</span></td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a">%s</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(language.getLanguage(), html(dashboardUrl), html(product), html(greeting), html(intro), html(link),
                html(action), html(linkFallback), html(link), html(footer));
        return new Email(recipient, subject, text, html);
    }

    /** The person types the name: it is escaped so they cannot inject HTML into the email. */
    static String html(String text) {
        StringBuilder output = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '&' -> output.append("&amp;");
                case '<' -> output.append("&lt;");
                case '>' -> output.append("&gt;");
                case '"' -> output.append("&quot;");
                case '\'' -> output.append("&#39;");
                default -> output.append(c);
            }
        }
        return output.toString();
    }
}
