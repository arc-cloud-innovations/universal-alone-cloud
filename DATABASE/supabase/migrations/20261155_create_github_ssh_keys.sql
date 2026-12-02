CREATE TABLE IF NOT EXISTS public.github_ssh_keys (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    key_id BIGINT,
    title TEXT NOT NULL DEFAULT 'ALONE Cloud Engine',
    public_key TEXT NOT NULL,
    private_key TEXT NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(user_id, key_id)
);

ALTER TABLE public.github_ssh_keys ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users manage own github_ssh_keys" ON public.github_ssh_keys;
CREATE POLICY "Users manage own github_ssh_keys"
    ON public.github_ssh_keys
    FOR ALL
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);
