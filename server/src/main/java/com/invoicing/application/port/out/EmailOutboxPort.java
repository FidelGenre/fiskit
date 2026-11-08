package com.invoicing.application.port.out;

import java.util.Objects;

/**
 * Outbox of emails to send. Enqueuing is a database write: it does not wait for the provider, and the
 * email is retried if the provider fails or the server restarts.
 */
public interface EmailOutboxPort {

    void enqueue(Email email);

    /**
     * @param text plain-text version, for mail clients without HTML
     * @param html formatted version
     */
    record Email(String recipient, String subject, String text, String html) {

        public Email {
            Objects.requireNonNull(recipient, "recipient");
            Objects.requireNonNull(subject, "subject");
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(html, "html");
        }

        /** The body may contain single-use links: it never goes to the logs. */
        @Override
        public String toString() {
            return "Email[para=" + recipient + ", asunto=" + subject + "]";
        }
    }
}
