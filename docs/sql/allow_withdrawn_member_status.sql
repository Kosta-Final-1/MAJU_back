-- Commit the constraint change before scanning existing rows.
BEGIN;

ALTER TABLE public.members
    DROP CONSTRAINT IF EXISTS members_status_check,
    ADD CONSTRAINT members_status_check CHECK (status IN ('ACTIVE', 'WITHDRAWN')) NOT VALID;

COMMIT;

-- Validate existing rows in a separate transaction.
BEGIN;

ALTER TABLE public.members VALIDATE CONSTRAINT members_status_check;

COMMIT;
