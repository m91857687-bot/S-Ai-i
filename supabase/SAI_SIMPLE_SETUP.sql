-- ============================================================================
-- S AI - Unified Simple Supabase Setup (Single SQL File)
-- انسخ هذا الملف بالكامل والصقه في Supabase SQL Editor ثم اضغط Run مرة واحدة فقط.
-- آمن لإعادة التشغيل (Idempotent) ويعتمد على RLS بحيث يرى كل مستخدم بياناته فقط.
-- ============================================================================

create extension if not exists pgcrypto;

-- 1. User Profiles
create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    display_name text,
    avatar_url text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

alter table public.profiles enable row level security;

drop policy if exists "profiles_select_own" on public.profiles;
create policy "profiles_select_own" on public.profiles
    for select to authenticated using (auth.uid() = id);

drop policy if exists "profiles_insert_own" on public.profiles;
create policy "profiles_insert_own" on public.profiles
    for insert to authenticated with check (auth.uid() = id);

drop policy if exists "profiles_update_own" on public.profiles;
create policy "profiles_update_own" on public.profiles
    for update to authenticated using (auth.uid() = id) with check (auth.uid() = id);

-- 2. Conversations & Messages
create table if not exists public.conversations (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    title text not null default 'محادثة جديدة',
    primary_model_key text default 's-ai',
    archived boolean not null default false,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists public.messages (
    id uuid primary key default gen_random_uuid(),
    conversation_id uuid not null references public.conversations(id) on delete cascade,
    owner_id uuid not null references auth.users(id) on delete cascade,
    role text not null check (role in ('user', 'assistant', 'system')),
    content text not null,
    attachment_metadata jsonb not null default '[]'::jsonb,
    request_id uuid,
    created_at timestamptz not null default now()
);

create index if not exists conversations_owner_updated_idx
    on public.conversations(owner_id, updated_at desc);
create index if not exists messages_conversation_created_idx
    on public.messages(conversation_id, created_at asc);
create index if not exists messages_owner_idx
    on public.messages(owner_id);

alter table public.conversations enable row level security;
alter table public.messages enable row level security;

drop policy if exists "conversations_select_own" on public.conversations;
create policy "conversations_select_own" on public.conversations
    for select to authenticated using (auth.uid() = owner_id);

drop policy if exists "conversations_insert_own" on public.conversations;
create policy "conversations_insert_own" on public.conversations
    for insert to authenticated with check (auth.uid() = owner_id);

drop policy if exists "conversations_update_own" on public.conversations;
create policy "conversations_update_own" on public.conversations
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

drop policy if exists "conversations_delete_own" on public.conversations;
create policy "conversations_delete_own" on public.conversations
    for delete to authenticated using (auth.uid() = owner_id);

drop policy if exists "messages_select_own" on public.messages;
create policy "messages_select_own" on public.messages
    for select to authenticated using (
        auth.uid() = owner_id and exists (
            select 1 from public.conversations c
            where c.id = conversation_id and c.owner_id = auth.uid()
        )
    );

drop policy if exists "messages_insert_own" on public.messages;
create policy "messages_insert_own" on public.messages
    for insert to authenticated with check (
        auth.uid() = owner_id and exists (
            select 1 from public.conversations c
            where c.id = conversation_id and c.owner_id = auth.uid()
        )
    );

drop policy if exists "messages_delete_own" on public.messages;
create policy "messages_delete_own" on public.messages
    for delete to authenticated using (auth.uid() = owner_id);

-- 3. User Settings
create table if not exists public.user_settings (
    owner_id uuid primary key references auth.users(id) on delete cascade,
    locale text not null default 'system' check (locale in ('system', 'ar', 'en', 'es', 'zh', 'pt')),
    theme text not null default 'system' check (theme in ('system', 'light', 'dark')),
    preferred_model_key text not null default 's-ai',
    updated_at timestamptz not null default now()
);

alter table public.user_settings enable row level security;

drop policy if exists "user_settings_select_own" on public.user_settings;
create policy "user_settings_select_own" on public.user_settings
    for select to authenticated using (auth.uid() = owner_id);

drop policy if exists "user_settings_insert_own" on public.user_settings;
create policy "user_settings_insert_own" on public.user_settings
    for insert to authenticated with check (auth.uid() = owner_id);

drop policy if exists "user_settings_update_own" on public.user_settings;
create policy "user_settings_update_own" on public.user_settings
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

-- 4. Personalization (Memories, Custom Instructions, About Me)
create table if not exists public.sai_memories (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    memory_key text not null,
    content text not null,
    category text not null default 'general',
    importance smallint not null default 3 check (importance between 1 and 5),
    source text not null default 'user' check (source in ('model', 'user')),
    enabled boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (owner_id, memory_key)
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

-- 5. Auto-create profile when a new user signs in with Google
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    insert into public.profiles (id, display_name, avatar_url)
    values (
        new.id,
        coalesce(new.raw_user_meta_data ->> 'full_name', new.raw_user_meta_data ->> 'name'),
        new.raw_user_meta_data ->> 'avatar_url'
    )
    on conflict (id) do nothing;
    return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
after insert on auth.users
for each row execute procedure public.handle_new_user();

-- 6. Multi-Worker User Cap Assignment (System #2: fixed max users per Worker account)
create table if not exists public.sai_worker_settings (
    id smallint primary key default 1 check (id = 1),
    max_users_per_worker integer not null default 30 check (max_users_per_worker between 1 and 10000),
    updated_at timestamptz not null default now()
);

insert into public.sai_worker_settings (id, max_users_per_worker)
values (1, 30)
on conflict (id) do nothing;

create table if not exists public.sai_user_worker_slots (
    user_id uuid primary key references auth.users(id) on delete cascade,
    worker_slot integer not null check (worker_slot >= 1),
    assigned_at timestamptz not null default now()
);

create index if not exists sai_user_worker_slots_slot_idx
    on public.sai_user_worker_slots(worker_slot);

alter table public.sai_worker_settings enable row level security;
alter table public.sai_user_worker_slots enable row level security;

drop policy if exists "sai_worker_settings_select_auth" on public.sai_worker_settings;
create policy "sai_worker_settings_select_auth" on public.sai_worker_settings
    for select to authenticated using (true);

drop policy if exists "sai_user_worker_slots_select_own" on public.sai_user_worker_slots;
create policy "sai_user_worker_slots_select_own" on public.sai_user_worker_slots
    for select to authenticated using (auth.uid() = user_id);

create or replace function public.assign_my_worker_slot(
    p_worker_count integer default 1,
    p_max_users_per_worker integer default null
)
returns integer
language plpgsql
security definer
set search_path = public
as $$
declare
    v_uid uuid := auth.uid();
    v_count integer := greatest(coalesce(p_worker_count, 1), 1);
    v_cap integer;
    v_existing integer;
    v_slot integer := 1;
    v_best_slot integer := 1;
    v_min_users bigint := 9223372036854775807;
    v_slot_users bigint;
    i integer;
begin
    if v_uid is null then
        return 1;
    end if;

    perform pg_advisory_xact_lock(9283741);

    select max_users_per_worker into v_cap
    from public.sai_worker_settings
    where id = 1;
    v_cap := greatest(coalesce(nullif(p_max_users_per_worker, 0), v_cap, 30), 1);

    select worker_slot into v_existing
    from public.sai_user_worker_slots
    where user_id = v_uid;

    if v_existing is not null and v_existing between 1 and v_count then
        return v_existing;
    end if;

    v_slot := null;
    for i in 1..v_count loop
        select count(*) into v_slot_users
        from public.sai_user_worker_slots
        where worker_slot = i;

        if v_slot_users < v_cap and v_slot is null then
            v_slot := i;
        end if;
        if v_slot_users < v_min_users then
            v_min_users := v_slot_users;
            v_best_slot := i;
        end if;
    end loop;

    if v_slot is null then
        v_slot := v_best_slot;
    end if;

    insert into public.sai_user_worker_slots (user_id, worker_slot)
    values (v_uid, v_slot)
    on conflict (user_id) do update
        set worker_slot = excluded.worker_slot;

    return v_slot;
end;
$$;

revoke all on function public.assign_my_worker_slot(integer, integer) from public;
grant execute on function public.assign_my_worker_slot(integer, integer) to authenticated;

