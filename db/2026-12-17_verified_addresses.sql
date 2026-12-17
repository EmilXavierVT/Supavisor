-- Retain existing address text; old rows remain unverified until explicitly selected.
BEGIN;
ALTER TABLE venues ADD COLUMN IF NOT EXISTS address_id varchar(36);
ALTER TABLE assignments ADD COLUMN IF NOT EXISTS address_id varchar(36);
COMMIT;
