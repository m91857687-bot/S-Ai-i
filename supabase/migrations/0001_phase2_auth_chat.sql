-- S AI Phase 2: account profile and cloud conversation storage.
-- Run in Supabase SQL Editor. RLS is enabled on every user-owned table.

create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    display_name text,
    avatar_url text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists public.conversations (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    title text not null default 'محادثة جديدة',
    primary_model_key text,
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
create index if not exists messages_owner_idx on public.messages(owner_id);

alter table public.profiles enable row level security;
alter table public.conversations enable row level security;
alter table public.messages enable row level security;

create policy "profiles_select_own" on public.profiles
    for select to authenticated using (auth.uid() = id);
create policy "profiles_insert_own" on public.profiles
    for insert to authenticated with check (auth.uid() = id);
create policy "profiles_update_own" on public.profiles
    for update to authenticated using (auth.uid() = id) with check (auth.uid() = id);

create policy "conversations_select_own" on public.conversations
    for select to authenticated using (auth.uid() = owner_id);
create policy "conversations_insert_own" on public.conversations
    for insert to authenticated with check (auth.uid() = owner_id);
create policy "conversations_update_own" on public.conversations
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
create policy "conversations_delete_own" on public.conversations
    for delete to authenticated using (auth.uid() = owner_id);

create policy "messages_select_own" on public.messages
    for select to authenticated using (
        auth.uid() = owner_id and exists (
            select 1 from public.conversations c
            where c.id = conversation_id and c.owner_id = auth.uid()
        )
    );
create policy "messages_insert_own" on public.messages
    for insert to authenticated with check (
        auth.uid() = owner_id and exists (
            select 1 from public.conversations c
            where c.id = conversation_id and c.owner_id = auth.uid()
        )
    );
create policy "messages_delete_own" on public.messages
    for delete to authenticated using (auth.uid() = owner_id);

-- Create a profile for each new auth user. Metadata is user-provided by the identity provider.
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
