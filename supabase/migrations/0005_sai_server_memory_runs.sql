-- S AI V6: server-side conversation memory, controller lineage, idempotency and generated artifacts.
-- Run after 0001-0004 in the real Supabase project.
-- The backend uses a server secret key (preferred) or legacy service_role key; it never ships to Android.

-- 1. Idempotent request ledger.
create table if not exists public.sai_request_runs (
    request_id uuid primary key,
    owner_id uuid not null references auth.users(id) on delete cascade,
    conversation_id uuid not null references public.conversations(id) on delete cascade,
    ecosystem_id smallint not null check (ecosystem_id between 1 and 3),
    status text not null check (status in ('RUNNING','COMPLETED','FAILED')),
    response_json jsonb,
    error_message text,
    started_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    completed_at timestamptz
);
create index if not exists sai_request_runs_owner_created_idx
    on public.sai_request_runs(owner_id, started_at desc);

-- 2. Durable controller task/lineage records.
create table if not exists public.sai_task_runs (
    id uuid primary key default gen_random_uuid(),
    request_id uuid not null references public.sai_request_runs(request_id) on delete cascade,
    conversation_id uuid not null references public.conversations(id) on delete cascade,
    round_number integer not null,
    task_id text not null,
    role text not null check (role in ('CHAT','VISION','DOCUMENTS','IMAGE','WHISPER')),
    execution_mode text not null check (execution_mode in ('SEQUENTIAL','PARALLEL')),
    status text not null check (status in ('RUNNING','COMPLETED','FAILED')),
    depends_on jsonb not null default '[]'::jsonb,
    input_attachment_ids jsonb not null default '[]'::jsonb,
    output_attachment_ids jsonb not null default '[]'::jsonb,
    result_summary text,
    result_json jsonb,
    duration_ms bigint,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique(request_id, task_id)
);
create index if not exists sai_task_runs_request_idx
    on public.sai_task_runs(request_id, round_number, created_at asc);

-- 3. Durable context state for follow-up messages and image lineage.
create table if not exists public.sai_context_states (
    conversation_id uuid primary key references public.conversations(id) on delete cascade,
    owner_id uuid not null references auth.users(id) on delete cascade,
    pending_question_prompt text,
    pending_question_message_id bigint,
    active_reference_image_id text,
    last_generated_image_id text,
    last_user_image_id text,
    image_edit_lineage jsonb not null default '[]'::jsonb,
    known_attachment_ids jsonb not null default '[]'::jsonb,
    recent_task_results jsonb not null default '[]'::jsonb,
    updated_at timestamptz not null default now()
);
create index if not exists sai_context_states_owner_idx
    on public.sai_context_states(owner_id, updated_at desc);

-- 4. Server-side attachment/artifact registry.
create table if not exists public.sai_attachments (
    attachment_id text primary key,
    owner_id uuid not null references auth.users(id) on delete cascade,
    conversation_id uuid not null references public.conversations(id) on delete cascade,
    kind text not null,
    file_name text not null,
    mime_type text not null,
    size_bytes bigint not null default 0,
    sha256 text,
    parent_attachment_id text,
    storage_path text,
    metadata jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index if not exists sai_attachments_owner_created_idx
    on public.sai_attachments(owner_id, created_at desc);
create index if not exists sai_attachments_conversation_idx
    on public.sai_attachments(conversation_id, created_at asc);

-- 5. Make generated image records idempotent with request_id.
alter table if exists public.generated_images
    add column if not exists request_id text;
create unique index if not exists generated_images_request_path_uidx
    on public.generated_images(owner_id, request_id, storage_path)
    where request_id is not null;

-- 6. Unique request/role pair prevents duplicate user/assistant messages on retried requests.
create unique index if not exists messages_request_role_uidx
    on public.messages(request_id, role)
    where request_id is not null;

-- 7. Private artifact bucket. Server uses the service/secret key and returns short-lived signed URLs.
insert into storage.buckets (id, name, public, file_size_limit)
values ('sai-artifacts', 'sai-artifacts', false, 52428800)
on conflict (id) do update set public = false, file_size_limit = 52428800;

-- Authenticated users may only read objects whose first path segment is their own auth.uid().
drop policy if exists "sai_artifacts_select_own" on storage.objects;
create policy "sai_artifacts_select_own"
on storage.objects for select to authenticated
using (
    bucket_id = 'sai-artifacts'
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

-- The application server uses its secret/service key and bypasses these policies.
-- These policies exist for direct authenticated access if that is enabled later.
drop policy if exists "sai_artifacts_insert_own" on storage.objects;
create policy "sai_artifacts_insert_own"
on storage.objects for insert to authenticated
with check (
    bucket_id = 'sai-artifacts'
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

drop policy if exists "sai_artifacts_delete_own" on storage.objects;
create policy "sai_artifacts_delete_own"
on storage.objects for delete to authenticated
using (
    bucket_id = 'sai-artifacts'
    and (storage.foldername(name))[1] = (select auth.uid()::text)
);

-- 8. RLS. Backend server access uses the elevated server key; Android uses normal authenticated access.
alter table public.sai_request_runs enable row level security;
alter table public.sai_task_runs enable row level security;
alter table public.sai_context_states enable row level security;
alter table public.sai_attachments enable row level security;

create policy "sai_request_runs_select_own" on public.sai_request_runs
    for select to authenticated using (auth.uid() = owner_id);
create policy "sai_request_runs_insert_own" on public.sai_request_runs
    for insert to authenticated with check (auth.uid() = owner_id);
create policy "sai_request_runs_update_own" on public.sai_request_runs
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

create policy "sai_task_runs_select_own" on public.sai_task_runs
    for select to authenticated using (
        exists (
            select 1 from public.sai_request_runs r
            where r.request_id = sai_task_runs.request_id and r.owner_id = auth.uid()
        )
    );

create policy "sai_context_states_select_own" on public.sai_context_states
    for select to authenticated using (auth.uid() = owner_id);
create policy "sai_context_states_insert_own" on public.sai_context_states
    for insert to authenticated with check (auth.uid() = owner_id);
create policy "sai_context_states_update_own" on public.sai_context_states
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

create policy "sai_attachments_select_own" on public.sai_attachments
    for select to authenticated using (auth.uid() = owner_id);
create policy "sai_attachments_insert_own" on public.sai_attachments
    for insert to authenticated with check (auth.uid() = owner_id);
create policy "sai_attachments_update_own" on public.sai_attachments
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
create policy "sai_attachments_delete_own" on public.sai_attachments
    for delete to authenticated using (auth.uid() = owner_id);
