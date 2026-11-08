package com.invoicing.domain.message;

import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

/**
 * The supported languages and their bundles: i18n/messages.properties (English, the default) and
 * i18n/messages_es.properties. A missing Spanish key falls back to English. Every text goes through
 * MessageFormat, so a literal apostrophe is written twice ('').
 */
public final class Messages {

    public static final Locale DEFAULT = Locale.ENGLISH;
    public static final Locale SPANISH = Locale.forLanguageTag("es");
    public static final List<Locale> SUPPORTED = List.of(DEFAULT, SPANISH);

    private static final String BUNDLE = "i18n/messages";
    private static final ResourceBundle.Control NO_SYSTEM_FALLBACK =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);
    private static final Map<Locale, ResourceBundle> BUNDLES = Map.of(
            DEFAULT, ResourceBundle.getBundle(BUNDLE, Locale.ROOT, NO_SYSTEM_FALLBACK),
            SPANISH, ResourceBundle.getBundle(BUNDLE, SPANISH, NO_SYSTEM_FALLBACK));

    private Messages() {
    }

    /** The supported locale for a language tag or locale; English when it is not supported. */
    public static Locale supported(Locale locale) {
        return locale != null && SPANISH.getLanguage().equals(locale.getLanguage()) ? SPANISH : DEFAULT;
    }

    public static Locale supported(String languageTag) {
        return languageTag == null || languageTag.isBlank() ? DEFAULT : supported(Locale.forLanguageTag(languageTag));
    }

    /**
     * The best supported language for an Accept-Language header value, for example "es-AR,es;q=0.9,en;q=0.8".
     * Ranges are tried by weight; English when none is Spanish or English, or the header is invalid.
     */
    public static Locale fromAcceptLanguage(String header) {
        if (header == null || header.isBlank()) {
            return DEFAULT;
        }
        try {
            for (Locale.LanguageRange range : Locale.LanguageRange.parse(header)) {
                String language = range.getRange().split("-")[0];
                if (range.getWeight() > 0 && SPANISH.getLanguage().equals(language)) {
                    return SPANISH;
                }
                if (range.getWeight() > 0 && DEFAULT.getLanguage().equals(language)) {
                    return DEFAULT;
                }
            }
        } catch (IllegalArgumentException e) {
            return DEFAULT;
        }
        return DEFAULT;
    }

    public static String format(Message message, Locale locale) {
        Locale target = supported(locale);
        Object[] args = message.args().stream()
                .map(arg -> arg instanceof Message nested ? format(nested, target) : arg)
                .toArray();
        return new MessageFormat(BUNDLES.get(target).getString(message.key()), target).format(args);
    }

    /** Whether the key exists in the English bundle, which has every key. */
    public static boolean exists(String key) {
        return BUNDLES.get(DEFAULT).containsKey(key);
    }
}
