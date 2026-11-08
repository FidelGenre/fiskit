package com.facturacion.application.usecase;

import com.facturacion.application.port.out.BandejaEmailPort.Email;
import java.util.Objects;

/**
 * Textos de los emails de la cuenta, en versión HTML y texto plano. El HTML es simple (tablas y
 * estilos en línea) porque muchos clientes de correo no soportan CSS moderno.
 *
 * <p>Account email texts, as HTML and plain text. The HTML is simple (tables, inline styles) because
 * many mail clients do not support modern CSS.
 */
public class PlantillasEmail {

    private final String producto;
    private final String urlPanel;

    /**
     * @param producto nombre visible del producto (por ejemplo Fiskit)
     * @param urlPanel URL pública del dashboard, sin barra final; los enlaces apuntan ahí
     */
    public PlantillasEmail(String producto, String urlPanel) {
        this.producto = Objects.requireNonNull(producto, "producto");
        String url = Objects.requireNonNull(urlPanel, "urlPanel");
        this.urlPanel = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    Email verificacion(String para, String nombre, String token) {
        String enlace = urlPanel + "/verify-email?token=" + token;
        return armar(para, "Confirmá tu email en " + producto, nombre,
                "Para terminar de crear tu cuenta, confirmá que este email es tuyo.",
                "Confirmar email", enlace,
                "El enlace vence en 48 horas. Si no creaste una cuenta, ignorá este mensaje.");
    }

    Email restablecimiento(String para, String nombre, String token) {
        String enlace = urlPanel + "/reset-password?token=" + token;
        return armar(para, "Elegí una contraseña nueva en " + producto, nombre,
                "Recibimos un pedido para cambiar la contraseña de tu cuenta.",
                "Elegir contraseña nueva", enlace,
                "El enlace vence en 1 hora y sirve una sola vez. Si no lo pediste, ignorá este mensaje: "
                        + "tu contraseña no cambia.");
    }

    Email contraseniaCambiada(String para, String nombre) {
        return armar(para, "Cambiaste tu contraseña en " + producto, nombre,
                "La contraseña de tu cuenta se cambió y cerramos todas las sesiones abiertas.",
                "Iniciar sesión", urlPanel + "/login",
                "Si no fuiste vos, respondé a este email cuanto antes.");
    }

    private Email armar(String para, String asunto, String nombre, String intro, String accion, String enlace,
            String pie) {
        String saludo = "Hola " + nombre + ",";
        String texto = saludo + "\n\n" + intro + "\n\n" + accion + ": " + enlace + "\n\n" + pie + "\n\n" + producto;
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
                """.formatted(html(producto), html(saludo), html(intro), html(enlace), html(accion), html(enlace),
                html(pie));
        return new Email(para, asunto, texto, html);
    }

    /** El nombre lo escribe la persona: se escapa para que no pueda inyectar HTML en el email. */
    static String html(String texto) {
        StringBuilder salida = new StringBuilder(texto.length());
        for (char c : texto.toCharArray()) {
            switch (c) {
                case '&' -> salida.append("&amp;");
                case '<' -> salida.append("&lt;");
                case '>' -> salida.append("&gt;");
                case '"' -> salida.append("&quot;");
                case '\'' -> salida.append("&#39;");
                default -> salida.append(c);
            }
        }
        return salida.toString();
    }
}
