-- Organizer accounts moved to Supabase Auth, so the local account table goes.
DROP TABLE IF EXISTS app_users;

-- Audit actors are now organizer email addresses, which can be longer than 50 chars.
ALTER TABLE audit_events ALTER COLUMN actor TYPE VARCHAR(255);
