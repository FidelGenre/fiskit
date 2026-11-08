package com.invoicing.domain.message;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Text for a person, kept as a key of the i18n/messages bundles plus its arguments, so each reader gets
 * it in their own language. Arguments are stored as text (numbers are not formatted per locale); an
 * argument that is itself a Message is translated too.
 *
 * @param key key in i18n/messages.properties
 * @param args values for {0}, {1}...: String or Message
 */
public record Message(String key, List<Object> args) {

    public Message {
        Objects.requireNonNull(key, "key");
        args = List.copyOf(args);
    }

    public static Message of(String key, Object... args) {
        List<Object> values = new ArrayList<>(args.length);
        for (Object arg : args) {
            values.add(arg instanceof Message ? arg : String.valueOf(arg));
        }
        return new Message(key, values);
    }

    public String in(Locale locale) {
        return Messages.format(this, locale);
    }

    public String english() {
        return in(Locale.ENGLISH);
    }
}
