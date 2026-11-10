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
     * @param replyTo where replies go; null for the platform's default
     * @param attachment optional file, for example a voucher PDF
     */
    record Email(String recipient, String subject, String text, String html, String replyTo, Attachment attachment) {

        public Email {
            Objects.requireNonNull(recipient, "recipient");
            Objects.requireNonNull(subject, "subject");
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(html, "html");
        }

        public Email(String recipient, String subject, String text, String html) {
            this(recipient, subject, text, html, null, null);
        }

        /** The body may contain single-use links: it never goes to the logs. */
        @Override
        public String toString() {
            return "Email[to=" + recipient + ", subject=" + subject + "]";
        }
    }

    record Attachment(String fileName, byte[] content) {

        public Attachment {
            Objects.requireNonNull(fileName, "fileName");
            Objects.requireNonNull(content, "content");
        }
    }
}
