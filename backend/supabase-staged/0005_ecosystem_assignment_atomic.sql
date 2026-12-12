-- Atomic permanent assignment: 1 -> 2 -> 3 -> 1. Backend/service-role only.
create table if not exists public.ecosystem_registration_counter (id smallint primary key default 1 check(id=1), last_registration_order bigint not null default 0, updated_at timestamptz not null default now());
insert into public.ecosystem_registration_counter(id,last_registration_order) values(1,0) on conflict(id) do nothing;
create table if not exists public.ecosystem_assignments (user_id uuid primary key references auth.users(id) on delete cascade, registration_order bigint not null unique, ecosystem_id smallint not null check(ecosystem_id between 1 and 3), assigned_at timestamptz not null default now());
alter table public.ecosystem_registration_counter enable row level security; alter table public.ecosystem_assignments enable row level security;
drop policy if exists ecosystem_counter_no_client on public.ecosystem_registration_counter; drop policy if exists ecosystem_assignments_no_client on public.ecosystem_assignments;
create policy ecosystem_counter_no_client on public.ecosystem_registration_counter for all to anon,authenticated using(false) with check(false);
create policy ecosystem_assignments_no_client on public.ecosystem_assignments for all to anon,authenticated using(false) with check(false);
create or replace function public.assign_user_ecosystem_round_robin(p_user_id uuid) returns smallint language plpgsql security definer set search_path=public as $$
declare v_existing smallint; v_order bigint; v_slot smallint;
begin
 if p_user_id is null then raise exception 'p_user_id is required'; end if;
 select ecosystem_id into v_existing from public.ecosystem_assignments where user_id=p_user_id; if v_existing is not null then return v_existing; end if;
 select last_registration_order into v_order from public.ecosystem_registration_counter where id=1 for update;
 v_order:=v_order+1; v_slot:=(((v_order-1)%3)+1)::smallint;
 update public.ecosystem_registration_counter set last_registration_order=v_order,updated_at=now() where id=1;
 insert into public.ecosystem_assignments(user_id,registration_order,ecosystem_id) values(p_user_id,v_order,v_slot) on conflict(user_id) do nothing;
 select ecosystem_id into v_existing from public.ecosystem_assignments where user_id=p_user_id; return v_existing;
end; $$;
revoke all on function public.assign_user_ecosystem_round_robin(uuid) from public,anon,authenticated;
grant execute on function public.assign_user_ecosystem_round_robin(uuid) to service_role;
