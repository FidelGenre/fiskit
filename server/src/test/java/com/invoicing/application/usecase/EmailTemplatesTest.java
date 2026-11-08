package com.invoicing.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.invoicing.application.port.out.EmailOutboxPort.Email;
import org.junit.jupiter.api.Test;

class EmailTemplatesTest {

    private final EmailTemplates templates = new EmailTemplates("Fiskit", "https://app.fiskit.test/");

    @Test
    void linkPointsToTheDashboardWithoutDoubleSlash() {
        Email email = templates.verification("ana@acme.com", "Ana", "vfy_abc");

        assertThat(email.subject()).isEqualTo("Confirmá tu email en Fiskit");
        assertThat(email.text()).contains("https://app.fiskit.test/verify-email?token=vfy_abc");
        assertThat(email.html()).contains("href=\"https://app.fiskit.test/verify-email?token=vfy_abc\"");
    }

    @Test
    void nameIsEscapedToPreventHtmlInjection() {
        Email email = templates.reset("ana@acme.com", "<script>alert('x')</script>", "rst_abc");

        assertThat(email.html()).doesNotContain("<script>").contains("&lt;script&gt;alert(&#39;x&#39;)");
        // Plain text is not interpreted as HTML: it stays the same
        assertThat(email.text()).contains("Hola <script>");
    }

    @Test
    void toStringHidesTheBody() {
        Email email = templates.reset("ana@acme.com", "Ana", "rst_secret");
        assertThat(email.toString()).doesNotContain("rst_secret");
    }
}
