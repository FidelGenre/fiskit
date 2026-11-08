package com.invoicing.application.usecase;

import java.util.Locale;
import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import org.junit.jupiter.api.Test;

class EmailTemplatesTest {

    private final EmailTemplates templates = new EmailTemplates("Fiskit", "https://app.fiskit.test/");

    @Test
    void linkPointsToTheDashboardWithoutDoubleSlash() {
        Email email = templates.verification("ana@acme.com", "Ana", "vfy_abc", Locale.ENGLISH);

        assertThat(email.subject()).isEqualTo("Confirm your email on Fiskit");
        assertThat(email.text()).contains("https://app.fiskit.test/verify-email?token=vfy_abc");
        assertThat(email.html()).contains("href=\"https://app.fiskit.test/verify-email?token=vfy_abc\"");
    }

    @Test
    void nameIsEscapedToPreventHtmlInjection() {
        Email email = templates.reset("ana@acme.com", "<script>alert('x')</script>", "rst_abc", Locale.ENGLISH);

        assertThat(email.html()).doesNotContain("<script>").contains("&lt;script&gt;alert(&#39;x&#39;)");
        // Plain text is not interpreted as HTML: it stays the same
        assertThat(email.text()).contains("Hi <script>");
    }

    @Test
    void spanishEmailUsesSpanishTexts() {
        Email email = templates.verification("ana@acme.com", "Ana", "vfy_abc", Locale.forLanguageTag("es-AR"));

        assertThat(email.subject()).isEqualTo("Confirmá tu email en Fiskit");
        assertThat(email.text()).startsWith("Hola Ana,");
        assertThat(email.html()).contains("<html lang=\"es\">").contains("Si el botón no funciona");
    }

    @Test
    void unsupportedLanguageFallsBackToEnglish() {
        Email email = templates.verification("ana@acme.com", "Ana", "vfy_abc", Locale.FRENCH);

        assertThat(email.subject()).isEqualTo("Confirm your email on Fiskit");
        assertThat(email.html()).contains("<html lang=\"en\">");
    }

    @Test
    void toStringHidesTheBody() {
        Email email = templates.reset("ana@acme.com", "Ana", "rst_secret", Locale.ENGLISH);
        assertThat(email.toString()).doesNotContain("rst_secret");
    }
}
