-- Emails to a company's customers: replies go to the company, and the voucher PDF goes attached.
-- Like the body, the attachment is deleted once sent.
ALTER TABLE email_outbox
    ADD COLUMN reply_to        text,
    ADD COLUMN attachment_name text,
    ADD COLUMN attachment      bytea;
