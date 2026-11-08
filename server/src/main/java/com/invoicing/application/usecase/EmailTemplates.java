package com.invoicing.application.usecase;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import java.util.Objects;

/**
 * Textos de los emails de la cuenta, en versión HTML y texto plano. El HTML es simple (tablas y
 * estilos en línea) porque muchos clientes de correo no soportan CSS moderno.
 *
 * <p>Account email texts, as HTML and plain text. The HTML is simple (tables, inline styles) because
 * many mail clients do not support modern CSS.
 */
public class EmailTemplates {

    private final String product;
    private final String dashboardUrl;

    /**
     * @param producto nombre visible del producto (por ejemplo Fiskit)
     * @param urlPanel URL pública del dashboard, sin barra final; los enlaces apuntan ahí
     */
    public EmailTemplates(String product, String dashboardUrl) {
        this.product = Objects.requireNonNull(product, "product");
        String url = Objects.requireNonNull(dashboardUrl, "dashboardUrl");
        this.dashboardUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    Email verification(String recipient, String name, String token) {
        String link = dashboardUrl + "/verify-email?token=" + token;
        return build(recipient, "Confirmá tu email en " + product, name,
                "Para terminar de crear tu cuenta, confirmá que este email es tuyo.",
                "Confirmar email", link,
                "El enlace vence en 48 horas. Si no creaste una cuenta, ignorá este mensaje.");
    }

    Email reset(String recipient, String name, String token) {
        String link = dashboardUrl + "/reset-password?token=" + token;
        return build(recipient, "Elegí una contraseña nueva en " + product, name,
                "Recibimos un pedido para cambiar la contraseña de tu cuenta.",
                "Elegir contraseña nueva", link,
                "El enlace vence en 1 hora y sirve una sola vez. Si no lo pediste, ignorá este mensaje: "
                        + "tu contraseña no cambia.");
    }

    Email passwordChanged(String recipient, String name) {
        return build(recipient, "Cambiaste tu contraseña en " + product, name,
                "La contraseña de tu cuenta se cambió y cerramos todas las sesiones abiertas.",
                "Iniciar sesión", dashboardUrl + "/login",
                "Si no fuiste vos, respondé a este email cuanto antes.");
    }

    private Email build(String recipient, String subject, String name, String intro, String action, String link,
            String pie) {
        String greeting = "Hola " + name + ",";
        String text = greeting + "\n\n" + intro + "\n\n" + action + ": " + link + "\n\n" + pie + "\n\n" + product;
        String html = """
                <!doctype html>
                <html lang="es"><body style="margin:0;background:#f4f4f5;font-family:Arial,Helvetica,sans-serif;color:#18181b">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="padding:32px 16px">
                <tr><td align="center">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:480px;background:#ffffff;border-radius:8px;padding:32px">
                <tr><td style="font-size:18px;font-weight:bold;padding-bottom:24px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:8px">%s</td></tr>
                <tr><td style="font-size:15px;line-height:22px;padding-bottom:24px">%s</td></tr>
                <tr><td style="padding-bottom:24px"><a href="%s" style="display:inline-block;background:#18181b;color:#ffffff;text-decoration:none;font-size:15px;font-weight:bold;padding:12px 20px;border-radius:6px">%s</a></td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a;padding-bottom:16px">Si el botón no funciona, copiá este enlace:<br><span style="word-break:break-all">%s</span></td></tr>
                <tr><td style="font-size:13px;line-height:19px;color:#71717a">%s</td></tr>
                </table>
                </td></tr></table>
                </body></html>
                """.formatted(html(product), html(greeting), html(intro), html(link), html(action), html(link),
                html(pie));
        return new Email(recipient, subject, text, html);
    }

    /** El nombre lo escribe la persona: se escapa para que no pueda inyectar HTML en el email. */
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
