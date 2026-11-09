package com.invoicing.application.usecase;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import com.invoicing.domain.message.Message;
import com.invoicing.domain.message.Messages;
import java.util.Locale;
import java.util.Objects;

/**
 * Account emails, as HTML and plain text, in the person's language (texts in i18n/messages). The HTML is
 * simple (tables, inline styles) because many mail clients do not support modern CSS.
 */
public class EmailTemplates {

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

    /** @param kind prefix of the subject, intro, action and footer keys in i18n/messages */
    private Email build(String recipient, String name, String kind, String link, Locale locale) {
        Locale language = Messages.supported(locale);
        String subject = Message.of(kind + ".subject", product).in(language);
        String intro = Message.of(kind + ".intro").in(language);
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
                <tr><td style="font-size:18px;font-weight:bold;padding-bottom:24px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:8px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:24px">%s</td></tr>
                <tr><td style="padding-bottom:24px"><a href="%s" style="display:inline-block;background:#18181b;color:#ffffff;text-decoration:none;font-size:15px;font-weight:bold;padding:12px 20px;border-radius:6px">%s</a></td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a;padding-bottom:16px">%s<br><span style="word-break:break-all">%s</span></td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a">%s</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(language.getLanguage(), html(product), html(greeting), html(intro), html(link),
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
