package com.invoicing.domain.message;

import java.util.Locale;

/**
 * An error whose text reaches a person. getMessage() returns it in English (for logs); the API and the
 * dashboard show it in the reader's language with {@link #message(Locale)}.
 */
public class LocalizedException extends RuntimeException {

    private final Message text;

    public LocalizedException(Message text) {
        this(text, null);
    }

    public LocalizedException(Message text, Throwable cause) {
        super(text.english(), cause);
        this.text = text;
    }

    public Message text() {
        return text;
    }

    public String message(Locale locale) {
        return text.in(locale);
    }
}
