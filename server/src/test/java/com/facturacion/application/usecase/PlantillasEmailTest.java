package com.facturacion.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.facturacion.application.port.out.BandejaEmailPort.Email;
import org.junit.jupiter.api.Test;

class PlantillasEmailTest {

    private final PlantillasEmail plantillas = new PlantillasEmail("Fiskit", "https://app.fiskit.test/");

    @Test
    void elEnlaceApuntaAlDashboardSinDobleBarra() {
        Email email = plantillas.verificacion("ana@acme.com", "Ana", "vfy_abc");

        assertThat(email.asunto()).isEqualTo("Confirmá tu email en Fiskit");
        assertThat(email.texto()).contains("https://app.fiskit.test/verify-email?token=vfy_abc");
        assertThat(email.html()).contains("href=\"https://app.fiskit.test/verify-email?token=vfy_abc\"");
    }

    @Test
    void elNombreSeEscapaParaNoInyectarHtml() {
        Email email = plantillas.restablecimiento("ana@acme.com", "<script>alert('x')</script>", "rst_abc");

        assertThat(email.html()).doesNotContain("<script>").contains("&lt;script&gt;alert(&#39;x&#39;)");
        // El texto plano no se interpreta como HTML: queda igual
        assertThat(email.texto()).contains("Hola <script>");
    }

    @Test
    void elToStringNoMuestraElCuerpo() {
        Email email = plantillas.restablecimiento("ana@acme.com", "Ana", "rst_secreto");
        assertThat(email.toString()).doesNotContain("rst_secreto");
    }
}
