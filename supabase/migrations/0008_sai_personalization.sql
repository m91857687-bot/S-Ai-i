-- S AI V8: durable personalization, memory, custom instructions, and optional About Me profile.
-- Run after 0007.

create table if not exists public.sai_memories (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    memory_key text not null,
    content text not null,
    category text not null default 'general',
    importance smallint not null default 3 check (importance between 1 and 5),
    source text not null default 'model' check (source in ('model','user')),
    enabled boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique(owner_id, memory_key)
);
create index if not exists sai_memories_owner_rank_idx
    on public.sai_memories(owner_id, enabled, importance desc, updated_at desc);

create table if not exists public.sai_custom_instructions (
    owner_id uuid primary key references auth.users(id) on delete cascade,
    instructions text not null default '',
    enabled boolean not null default false,
    updated_at timestamptz not null default now()
);

create table if not exists public.sai_user_profiles (
    owner_id uuid primary key references auth.users(id) on delete cascade,
    about_me_enabled boolean not null default true,
    profile_text text not null default '',
    updated_at timestamptz not null default now()
);

alter table public.sai_memories enable row level security;
alter table public.sai_custom_instructions enable row level security;
alter table public.sai_user_profiles enable row level security;

drop policy if exists "sai_memories_select_own" on public.sai_memories;
create policy "sai_memories_select_own" on public.sai_memories
    for select to authenticated using (auth.uid() = owner_id);

drop policy if exists "sai_memories_insert_own" on public.sai_memories;
create policy "sai_memories_insert_own" on public.sai_memories
    for insert to authenticated with check (auth.uid() = owner_id);

drop policy if exists "sai_memories_update_own" on public.sai_memories;
create policy "sai_memories_update_own" on public.sai_memories
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

drop policy if exists "sai_memories_delete_own" on public.sai_memories;
create policy "sai_memories_delete_own" on public.sai_memories
    for delete to authenticated using (auth.uid() = owner_id);

drop policy if exists "sai_custom_instructions_select_own" on public.sai_custom_instructions;
create policy "sai_custom_instructions_select_own" on public.sai_custom_instructions
    for select to authenticated using (auth.uid() = owner_id);

drop policy if exists "sai_custom_instructions_insert_own" on public.sai_custom_instructions;
create policy "sai_custom_instructions_insert_own" on public.sai_custom_instructions
    for insert to authenticated with check (auth.uid() = owner_id);

drop policy if exists "sai_custom_instructions_update_own" on public.sai_custom_instructions;
create policy "sai_custom_instructions_update_own" on public.sai_custom_instructions
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

drop policy if exists "sai_custom_instructions_delete_own" on public.sai_custom_instructions;
create policy "sai_custom_instructions_delete_own" on public.sai_custom_instructions
    for delete to authenticated using (auth.uid() = owner_id);

drop policy if exists "sai_user_profiles_select_own" on public.sai_user_profiles;
create policy "sai_user_profiles_select_own" on public.sai_user_profiles
    for select to authenticated using (auth.uid() = owner_id);

drop policy if exists "sai_user_profiles_insert_own" on public.sai_user_profiles;
create policy "sai_user_profiles_insert_own" on public.sai_user_profiles
    for insert to authenticated with check (auth.uid() = owner_id);

drop policy if exists "sai_user_profiles_update_own" on public.sai_user_profiles;
create policy "sai_user_profiles_update_own" on public.sai_user_profiles
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

drop policy if exists "sai_user_profiles_delete_own" on public.sai_user_profiles;
create policy "sai_user_profiles_delete_own" on public.sai_user_profiles
    for delete to authenticated using (auth.uid() = owner_id);

-- Expand the optional client language preference list to the five requested app languages.
alter table public.user_settings drop constraint if exists user_settings_locale_check;
alter table public.user_settings
    add constraint user_settings_locale_check
    check (locale in ('system', 'ar', 'en', 'es', 'zh', 'pt'));
