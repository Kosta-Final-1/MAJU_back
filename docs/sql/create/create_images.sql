BEGIN;

CREATE TABLE public.images (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES public.members (id),
    storage_path VARCHAR(255) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(255) NOT NULL,
    file_size INTEGER NOT NULL,
    caption VARCHAR(255),
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    deleted_at TIMESTAMPTZ(6),
    CONSTRAINT ck_images_file_size CHECK (file_size BETWEEN 1 AND 5242880)
);

CREATE INDEX idx_images_owner_id ON public.images (owner_id);

COMMIT;
