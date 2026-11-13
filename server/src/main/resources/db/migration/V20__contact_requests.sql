-- Messages from the "Let's talk" button on the pricing page. They are stored first, so none is lost if the
-- email to the admin fails; the admin panel lists them.
CREATE TABLE contact_requests (
    id          bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email       text        NOT NULL,
    message     text        NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_contact_requests_created ON contact_requests (created_at DESC);

GRANT SELECT, INSERT ON contact_requests TO invoicing_app;
