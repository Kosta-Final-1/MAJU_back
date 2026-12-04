ALTER TABLE public.members
    DROP CONSTRAINT IF EXISTS members_status_check,
    ADD CONSTRAINT members_status_check CHECK (status IN ('ACTIVE', 'WITHDRAWN'));
