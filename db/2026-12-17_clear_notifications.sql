BEGIN;
ALTER TABLE shift_notifications ADD COLUMN IF NOT EXISTS cleared_at timestamp(6) with time zone;
COMMIT;
