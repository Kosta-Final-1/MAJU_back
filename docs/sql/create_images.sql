CREATE TABLE public.images (
    id UUID PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES public.members (id),
    storage_key VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_images_owner_id ON public.images (owner_id);
