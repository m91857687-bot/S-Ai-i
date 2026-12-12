-- S AI Phase 5: cloud settings profile. STAGED ONLY: do not execute until all five phases finish.
create table if not exists public.user_settings (
    owner_id uuid primary key references auth.users(id) on delete cascade,
    locale text not null default 'system' check (locale in ('system', 'ar', 'en')),
    theme text not null default 'system' check (theme in ('system', 'light', 'dark')),
    preferred_model_key text not null default 'gemma-primary',
    updated_at timestamptz not null default now()
);

alter table public.user_settings enable row level security;

create policy "user_settings_select_own" on public.user_settings
    for select to authenticated using (auth.uid() = owner_id);
create policy "user_settings_insert_own" on public.user_settings
    for insert to authenticated with check (auth.uid() = owner_id);
create policy "user_settings_update_own" on public.user_settings
    for update to authenticated using (auth.uid() = owner_id)
    with check (auth.uid() = owner_id);
