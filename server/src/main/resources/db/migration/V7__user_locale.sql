-- Language of each person's account emails (verification, password reset). It is the browser language
-- at sign-up and is updated on every login. Existing accounts get English, the default.
ALTER TABLE users ADD COLUMN locale text NOT NULL DEFAULT 'en' CHECK (locale IN ('en', 'es'));
