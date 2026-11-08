package com.invoicing.domain.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MessagesTest {

    private static final Locale SPANISH = Locale.forLanguageTag("es");

    @Test
    void bothLanguagesHaveTheSameKeys() throws IOException {
        assertThat(bundle("i18n/messages_es.properties").stringPropertyNames())
                .containsExactlyInAnyOrderElementsOf(bundle("i18n/messages.properties").stringPropertyNames());
    }

    @Test
    void everyKeyUsedInTheCodeExists() throws IOException {
        Pattern usage = Pattern.compile("Message\\.of\\(\\s*\"([a-zA-Z.]+)\"");
        Set<String> used = new HashSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher matcher = usage.matcher(Files.readString(file));
                while (matcher.find()) {
                    used.add(matcher.group(1));
                }
            }
        }
        assertThat(used).isNotEmpty();
        assertThat(used).allMatch(Messages::exists, "exists in i18n/messages.properties");
    }

    @Test
    void formatsArgumentsAndNestedMessages() {
        Message message = Message.of("credential.notConfigured", Message.of("environment.live"));

        assertThat(message.english())
                .isEqualTo("There is no active tax authority certificate for production. Upload it from the dashboard.");
        assertThat(message.in(SPANISH))
                .isEqualTo("No hay un certificado de la autoridad fiscal activo para producción. Subilo desde el dashboard.");
    }

    @Test
    void apostrophesAndNumbersAreKeptAsWritten() {
        assertThat(Message.of("idempotency.conflict", "abc").english())
                .isEqualTo("The idempotency key 'abc' was already used with different data");
        assertThat(Message.of("invoice.total.sum", 12345.5, 1000).in(SPANISH))
                .contains("(12345.5)").contains("(1000)");
    }

    @Test
    void unsupportedLanguagesUseEnglish() {
        assertThat(Message.of("email.invalid").in(Locale.FRENCH)).isEqualTo("The email is not valid");
        assertThat(Message.of("email.invalid").in(null)).isEqualTo("The email is not valid");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "null|en",
            "''|en",
            "es-AR,es;q=0.9,en;q=0.8|es",
            "en-US,en;q=0.9,es;q=0.8|en",
            "fr-FR,es;q=0.5|es",
            "fr-FR,de;q=0.5|en",
            "es;q=0.4,en;q=0.9|en",
            "es;q=0|en",
            "*|en",
            "not a header;;;|en"})
    void negotiatesTheLanguageFromAcceptLanguage(String header, String expected) {
        assertThat(Messages.fromAcceptLanguage(header).getLanguage()).isEqualTo(expected);
    }

    private static Properties bundle(String path) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = MessagesTest.class.getClassLoader().getResourceAsStream(path)) {
            properties.load(new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8));
        }
        return properties;
    }
}
