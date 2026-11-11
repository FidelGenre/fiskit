-- Transfers between people (money_transfer) are usually personal: by default they are not invoiced,
-- only sales (payment links, QR, cards).
ALTER TABLE payment_connections ADD COLUMN skip_transfers boolean NOT NULL DEFAULT true;
