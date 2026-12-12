-- S AI V9: Owner-only Admin worker pool management, distribution config, user analytics & account management.
-- Run after 0008.

create table if not exists public.sai_worker_nodes (
    id uuid primary key default gen_random_uuid(),
    name text not null,
    worker_url text not null unique,
    ecosystem_id smallint not null default 1 check (ecosystem_id between 1 and 3),
    max_users integer not null default 30 check (max_users between 1 and 10000),
    is_active boolean not null default true,
    notes text not null default '',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists public.sai_distribution_config (
    id smallint primary key check (id = 1),
    routing_mode text not null default 'user_quota_slot' check (routing_mode in ('user_quota_slot', 'round_robin', 'failover_only')),
    default_max_users_per_worker integer not null default 30 check (default_max_users_per_worker between 1 and 10000),
    ecosystem_count smallint not null default 3 check (ecosystem_count between 1 and 3),
    updated_at timestamptz not null default now()
);

insert into public.sai_distribution_config (id, routing_mode, default_max_users_per_worker, ecosystem_count)
values (1, 'user_quota_slot', 30, 3)
on conflict (id) do nothing;

alter table public.sai_worker_nodes enable row level security;
alter table public.sai_distribution_config enable row level security;

drop policy if exists sai_worker_nodes_deny_clients on public.sai_worker_nodes;
create policy sai_worker_nodes_deny_clients on public.sai_worker_nodes
    for all to anon, authenticated using (false) with check (false);

drop policy if exists sai_distribution_config_deny_clients on public.sai_distribution_config;
create policy sai_distribution_config_deny_clients on public.sai_distribution_config
    for all to anon, authenticated using (false) with check (false);

-- Owner-only analytics & user distribution RPCs (service_role only; enforced by worker verifying JWT email === ADMIN_EMAIL).
create or replace function public.admin_get_overview_stats()
returns jsonb
language plpgsql
security definer
set search_path = public, auth
as $$
declare
    v_total_users bigint;
    v_total_conversations bigint;
    v_total_messages bigint;
    v_total_requests bigint;
    v_eco_counts jsonb;
    v_dist jsonb;
    v_workers_count bigint;
begin
    select count(*) into v_total_users from auth.users;
    select count(*) into v_total_conversations from public.conversations;
    select count(*) into v_total_messages from public.messages;
    select count(*) into v_total_requests from public.sai_request_runs;
    select count(*) into v_workers_count from public.sai_worker_nodes where is_active = true;

    select coalesce(jsonb_object_agg(ecosystem_id::text, cnt), '{}'::jsonb)
    into v_eco_counts
    from (
        select ecosystem_id, count(*) as cnt
        from public.ecosystem_assignments
        group by ecosystem_id
    ) s;

    select to_jsonb(d) into v_dist from public.sai_distribution_config d where id = 1;

    return jsonb_build_object(
        'totalUsers', v_total_users,
        'totalConversations', v_total_conversations,
        'totalMessages', v_total_messages,
        'totalRequests', v_total_requests,
        'activeWorkersCount', v_workers_count,
        'ecosystemUserCounts', v_eco_counts,
        'distribution', v_dist
    );
end;
$$;
revoke all on function public.admin_get_overview_stats() from public, anon, authenticated;
grant execute on function public.admin_get_overview_stats() to service_role;

create or replace function public.admin_list_users(p_limit integer default 200)
returns jsonb
language sql
security definer
set search_path = public, auth
as $$
    select coalesce(jsonb_agg(row_to_json(t)), '[]'::jsonb)
    from (
        select
            u.id,
            u.email,
            coalesce(u.raw_user_meta_data->>'full_name', u.raw_user_meta_data->>'name', '') as display_name,
            u.created_at,
            u.last_sign_in_at,
            ea.ecosystem_id,
            ea.registration_order,
            (select count(*) from public.conversations c where c.owner_id = u.id) as conversation_count,
            (select count(*) from public.messages m where m.owner_id = u.id) as message_count
        from auth.users u
        left join public.ecosystem_assignments ea on ea.user_id = u.id
        order by u.created_at desc
        limit greatest(1, least(coalesce(p_limit, 200), 1000))
    ) t;
$$;
revoke all on function public.admin_list_users(integer) from public, anon, authenticated;
grant execute on function public.admin_list_users(integer) to service_role;

create or replace function public.admin_set_user_ecosystem(p_user_id uuid, p_ecosystem_id smallint)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
    v_next_order bigint;
begin
    if p_ecosystem_id < 1 or p_ecosystem_id > 3 then
        raise exception 'Invalid ecosystem_id %', p_ecosystem_id;
    end if;

    if exists (select 1 from public.ecosystem_assignments where user_id = p_user_id) then
        update public.ecosystem_assignments
           set ecosystem_id = p_ecosystem_id
         where user_id = p_user_id;
    else
        update public.ecosystem_registration_counter
           set last_registration_order = last_registration_order + 1,
               updated_at = now()
         where id = 1
        returning last_registration_order into v_next_order;

        insert into public.ecosystem_assignments (user_id, registration_order, ecosystem_id)
        values (p_user_id, coalesce(v_next_order, 1), p_ecosystem_id)
        on conflict (user_id) do update set ecosystem_id = excluded.ecosystem_id;
    end if;
end;
$$;
revoke all on function public.admin_set_user_ecosystem(uuid, smallint) from public, anon, authenticated;
grant execute on function public.admin_set_user_ecosystem(uuid, smallint) to service_role;
