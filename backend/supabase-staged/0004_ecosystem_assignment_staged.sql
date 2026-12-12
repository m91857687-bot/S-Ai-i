-- S AI Staged Ecosystem Round-Robin Assignment SQL (NOT EXECUTED — review before running in Supabase).
-- Assigns each newly registered Google user permanently to Ecosystem 1, 2, or 3 in strict round-robin order:
-- User 1 -> 1, User 2 -> 2, User 3 -> 3, User 4 -> 1 ...

create table if not exists public.ecosystem_sequence (
    id smallint primary key default 1 check (id = 1),
    next_slot bigint not null default 0
);

insert into public.ecosystem_sequence (id, next_slot)
values (1, 0)
on conflict (id) do nothing;

create table if not exists public.user_ecosystems (
    user_id uuid primary key references auth.users(id) on delete cascade,
    ecosystem_slot smallint not null check (ecosystem_slot in (1, 2, 3)),
    assigned_at timestamptz not null default now()
);

alter table public.ecosystem_sequence enable row level security;
alter table public.user_ecosystems enable row level security;

-- Lock down direct client access: only trusted service_role / backend worker reads or assigns ecosystems.
create policy "deny_all_client_ecosystem_seq" on public.ecosystem_sequence
    for all to authenticated, anon using (false) with check (false);

create policy "deny_all_client_user_ecosystems" on public.user_ecosystems
    for all to authenticated, anon using (false) with check (false);

create or replace function public.assign_user_ecosystem_round_robin(p_user_id uuid)
returns smallint
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_existing smallint;
    v_seq bigint;
    v_slot smallint;
begin
    select ecosystem_slot into v_existing
    from public.user_ecosystems
    where user_id = p_user_id;

    if v_existing is not null then
        return v_existing;
    end if;

    update public.ecosystem_sequence
    set next_slot = next_slot + 1
    where id = 1
    returning next_slot into v_seq;

    v_slot := (((v_seq - 1) % 3) + 1)::smallint;

    insert into public.user_ecosystems (user_id, ecosystem_slot)
    values (p_user_id, v_slot)
    on conflict (user_id) do nothing;

    select ecosystem_slot into v_existing
    from public.user_ecosystems
    where user_id = p_user_id;

    return v_existing;
end;
$$;
