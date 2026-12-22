-- ============================================================================
-- S AI V10: Incremental & Idempotent Admin Monitoring, Telemetry, Bans & App Controls
-- آمن للتشغيل فوق أي قاعدة بيانات قديمة (0001..0009) أو فوق SAI_SIMPLE_SETUP.sql بدون حذف أي بيانات!
-- انسخ هذا الملف والصقه في Supabase SQL Editor ثم اضغط Run.
-- ============================================================================

create extension if not exists pgcrypto;

-- 1. Ensure worker pool & distribution tables exist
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

-- 2. Ensure ecosystem assignment tables exist (for DBs that only ran SAI_SIMPLE_SETUP.sql)
create table if not exists public.ecosystem_registration_counter (
    id smallint primary key check (id = 1),
    last_registration_order bigint not null default 0,
    updated_at timestamptz not null default now()
);

insert into public.ecosystem_registration_counter (id, last_registration_order)
values (1, 0)
on conflict (id) do nothing;

create table if not exists public.ecosystem_assignments (
    user_id uuid primary key references auth.users(id) on delete cascade,
    registration_order bigint not null unique,
    ecosystem_id smallint not null check (ecosystem_id between 1 and 3),
    assigned_at timestamptz not null default now()
);

-- 3. Ensure request telemetry ledger exists and stays compatible with 0005_sai_server_memory_runs.sql
create table if not exists public.sai_request_runs (
    request_id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    conversation_id uuid,
    ecosystem_id smallint not null default 1 check (ecosystem_id between 1 and 3),
    status text not null default 'COMPLETED' check (status in ('RUNNING', 'COMPLETED', 'FAILED')),
    response_json jsonb,
    error_message text,
    started_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    completed_at timestamptz
);

-- Safely upgrade older 0005 sai_request_runs schema in place without losing rows
alter table public.sai_request_runs add column if not exists user_email text;
alter table public.sai_request_runs add column if not exists endpoint text not null default '/v1/orchestrate';
alter table public.sai_request_runs add column if not exists task_summary text;
alter table public.sai_request_runs add column if not exists models_used jsonb not null default '[]'::jsonb;
alter table public.sai_request_runs add column if not exists auto_routes jsonb not null default '[]'::jsonb;
alter table public.sai_request_runs add column if not exists elapsed_ms integer not null default 0;
alter table public.sai_request_runs alter column conversation_id drop not null;
alter table public.sai_request_runs alter column ecosystem_id set default 1;
alter table public.sai_request_runs drop constraint if exists sai_request_runs_conversation_id_fkey;

create index if not exists sai_request_runs_owner_created_idx
    on public.sai_request_runs(owner_id, started_at desc);
create index if not exists sai_request_runs_started_idx
    on public.sai_request_runs(started_at desc);

-- 4. Banned users registry (instant ban enforcement + reason tracking)
create table if not exists public.sai_banned_users (
    user_id uuid primary key references auth.users(id) on delete cascade,
    email text,
    reason text not null default '',
    banned_by text not null default '',
    is_banned boolean not null default true,
    banned_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

-- 5. Content reports submitted from S AI app
create table if not exists public.sai_content_reports (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid references auth.users(id) on delete set null,
    user_email text,
    conversation_id text,
    message_id text,
    reason text not null,
    details text not null default '',
    message_excerpt text not null default '',
    status text not null default 'open' check (status in ('open', 'resolved', 'dismissed')),
    resolved_by text,
    resolved_at timestamptz,
    created_at timestamptz not null default now()
);

create index if not exists sai_content_reports_status_created_idx
    on public.sai_content_reports(status, created_at desc);

-- 6. Global live app controls managed from Admin app
create table if not exists public.sai_app_config (
    id smallint primary key check (id = 1),
    maintenance_mode boolean not null default false,
    maintenance_message text not null default 'التطبيق تحت الصيانة حاليًا، يرجى المحاولة بعد قليل.',
    allow_image_gen boolean not null default true,
    allow_web_search boolean not null default true,
    allow_file_gen boolean not null default true,
    allow_voice boolean not null default true,
    global_notice text not null default '',
    updated_at timestamptz not null default now()
);

insert into public.sai_app_config (id)
values (1)
on conflict (id) do nothing;

-- 7. RLS policies
alter table public.sai_worker_nodes enable row level security;
alter table public.sai_distribution_config enable row level security;
alter table public.ecosystem_registration_counter enable row level security;
alter table public.ecosystem_assignments enable row level security;
alter table public.sai_request_runs enable row level security;
alter table public.sai_banned_users enable row level security;
alter table public.sai_content_reports enable row level security;
alter table public.sai_app_config enable row level security;

drop policy if exists sai_worker_nodes_deny_clients on public.sai_worker_nodes;
create policy sai_worker_nodes_deny_clients on public.sai_worker_nodes
    for all to anon, authenticated using (false) with check (false);

drop policy if exists sai_distribution_config_deny_clients on public.sai_distribution_config;
create policy sai_distribution_config_deny_clients on public.sai_distribution_config
    for all to anon, authenticated using (false) with check (false);

drop policy if exists ecosystem_counter_client_deny on public.ecosystem_registration_counter;
create policy ecosystem_counter_client_deny on public.ecosystem_registration_counter
    for all to anon, authenticated using (false) with check (false);

drop policy if exists ecosystem_assignments_client_deny on public.ecosystem_assignments;
create policy ecosystem_assignments_client_deny on public.ecosystem_assignments
    for all to anon, authenticated using (false) with check (false);

drop policy if exists sai_banned_users_deny_clients on public.sai_banned_users;
create policy sai_banned_users_deny_clients on public.sai_banned_users
    for all to anon, authenticated using (false) with check (false);

drop policy if exists sai_app_config_deny_clients on public.sai_app_config;
create policy sai_app_config_deny_clients on public.sai_app_config
    for all to anon, authenticated using (false) with check (false);

drop policy if exists sai_request_runs_select_own on public.sai_request_runs;
create policy sai_request_runs_select_own on public.sai_request_runs
    for select to authenticated using (auth.uid() = owner_id);

drop policy if exists sai_request_runs_insert_own on public.sai_request_runs;
create policy sai_request_runs_insert_own on public.sai_request_runs
    for insert to authenticated with check (auth.uid() = owner_id);

drop policy if exists sai_request_runs_update_own on public.sai_request_runs;
create policy sai_request_runs_update_own on public.sai_request_runs
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

drop policy if exists sai_content_reports_insert_own on public.sai_content_reports;
create policy sai_content_reports_insert_own on public.sai_content_reports
    for insert to authenticated with check (auth.uid() = owner_id);

drop policy if exists sai_content_reports_select_own on public.sai_content_reports;
create policy sai_content_reports_select_own on public.sai_content_reports
    for select to authenticated using (auth.uid() = owner_id);

-- 8. Admin RPCs (service_role only)
create or replace function public.admin_get_overview_stats()
returns jsonb
language plpgsql
security definer
set search_path = public, auth
as $$
declare
    v_total_users bigint;
    v_active_24h bigint;
    v_active_7d bigint;
    v_banned_users bigint;
    v_total_conversations bigint;
    v_total_messages bigint;
    v_total_requests bigint;
    v_failed_24h bigint;
    v_open_reports bigint;
    v_eco_counts jsonb;
    v_dist jsonb;
    v_workers_count bigint;
begin
    select count(*) into v_total_users from auth.users;
    select count(*) into v_active_24h from auth.users where last_sign_in_at >= now() - interval '24 hours';
    select count(*) into v_active_7d from auth.users where last_sign_in_at >= now() - interval '7 days';

    select count(*) into v_banned_users
    from auth.users u
    left join public.sai_banned_users b on b.user_id = u.id
    where coalesce(b.is_banned, false) = true
       or (u.banned_until is not null and u.banned_until > now());

    select count(*) into v_total_conversations from public.conversations;
    select count(*) into v_total_messages from public.messages;
    select count(*) into v_total_requests from public.sai_request_runs;
    select count(*) into v_failed_24h
    from public.sai_request_runs
    where status = 'FAILED' and started_at >= now() - interval '24 hours';

    select count(*) into v_open_reports from public.sai_content_reports where status = 'open';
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
        'activeUsers24h', v_active_24h,
        'activeUsers7d', v_active_7d,
        'bannedUsersCount', v_banned_users,
        'totalConversations', v_total_conversations,
        'totalMessages', v_total_messages,
        'totalRequests', v_total_requests,
        'failedRequests24h', v_failed_24h,
        'openReportsCount', v_open_reports,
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
            (select count(*) from public.messages m where m.owner_id = u.id) as message_count,
            (select count(*) from public.sai_request_runs r where r.owner_id = u.id) as request_count,
            (coalesce(b.is_banned, false) or (u.banned_until is not null and u.banned_until > now())) as is_banned,
            coalesce(b.reason, '') as ban_reason,
            b.banned_at
        from auth.users u
        left join public.ecosystem_assignments ea on ea.user_id = u.id
        left join public.sai_banned_users b on b.user_id = u.id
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

    if to_regclass('public.sai_user_worker_slots') is not null then
        insert into public.sai_user_worker_slots (user_id, worker_slot)
        values (p_user_id, p_ecosystem_id::integer)
        on conflict (user_id) do update set worker_slot = excluded.worker_slot;
    end if;
end;
$$;
revoke all on function public.admin_set_user_ecosystem(uuid, smallint) from public, anon, authenticated;
grant execute on function public.admin_set_user_ecosystem(uuid, smallint) to service_role;

create or replace function public.admin_list_activity(p_limit integer default 60)
returns jsonb
language sql
security definer
set search_path = public, auth
as $$
    select coalesce(jsonb_agg(row_to_json(t)), '[]'::jsonb)
    from (
        select
            r.request_id,
            r.owner_id,
            coalesce(nullif(r.user_email, ''), u.email, '') as user_email,
            r.conversation_id,
            coalesce(r.endpoint, '/v1/orchestrate') as endpoint,
            r.status,
            coalesce(r.task_summary, '') as task_summary,
            coalesce(r.models_used, '[]'::jsonb) as models_used,
            coalesce(r.auto_routes, '[]'::jsonb) as auto_routes,
            coalesce(r.elapsed_ms, 0) as elapsed_ms,
            r.error_message,
            r.started_at
        from public.sai_request_runs r
        left join auth.users u on u.id = r.owner_id
        order by r.started_at desc
        limit greatest(1, least(coalesce(p_limit, 60), 300))
    ) t;
$$;
revoke all on function public.admin_list_activity(integer) from public, anon, authenticated;
grant execute on function public.admin_list_activity(integer) to service_role;

create or replace function public.admin_get_user_conversations(p_user_id uuid, p_limit integer default 25)
returns jsonb
language sql
security definer
set search_path = public
as $$
    select coalesce(jsonb_agg(row_to_json(t)), '[]'::jsonb)
    from (
        select
            c.id,
            c.title,
            c.created_at,
            c.updated_at,
            (select count(*) from public.messages m where m.conversation_id = c.id) as message_count,
            (
                select coalesce(jsonb_agg(row_to_json(pm)), '[]'::jsonb)
                from (
                    select m2.role, left(m2.content, 240) as content, m2.created_at
                    from public.messages m2
                    where m2.conversation_id = c.id
                    order by m2.created_at desc
                    limit 4
                ) pm
            ) as recent_messages
        from public.conversations c
        where c.owner_id = p_user_id
        order by c.updated_at desc
        limit greatest(1, least(coalesce(p_limit, 25), 100))
    ) t;
$$;
revoke all on function public.admin_get_user_conversations(uuid, integer) from public, anon, authenticated;
grant execute on function public.admin_get_user_conversations(uuid, integer) to service_role;
