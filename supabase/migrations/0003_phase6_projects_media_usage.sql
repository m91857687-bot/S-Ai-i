-- S AI Phase 6: Website Projects, Incremental Revisions, Generated Images, and Usage Telemetry.
-- STAGED ONLY: Review carefully and execute manually in Supabase SQL Editor after reviewing.
-- Do NOT execute automatically during development.

-- 1. Extend messages cleanly for intent & vision context tracking
alter table if exists public.messages
    add column if not exists intent_type text,
    add column if not exists vision_summary text;

-- 2. Website Studio Projects
create table if not exists public.website_projects (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    name text not null,
    description text not null default '',
    entry_point text not null default 'index.html',
    files_manifest jsonb not null default '[]'::jsonb,
    features jsonb not null default '[]'::jsonb,
    last_operation_status text not null default 'READY',
    storage_path text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create index if not exists website_projects_owner_updated_idx
    on public.website_projects(owner_id, updated_at desc);

alter table public.website_projects enable row level security;

create policy "website_projects_select_own" on public.website_projects
    for select to authenticated using (auth.uid() = owner_id);
create policy "website_projects_insert_own" on public.website_projects
    for insert to authenticated with check (auth.uid() = owner_id);
create policy "website_projects_update_own" on public.website_projects
    for update to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);
create policy "website_projects_delete_own" on public.website_projects
    for delete to authenticated using (auth.uid() = owner_id);

-- 3. Website Project Revisions (tracks added, modified, deleted files per prompt)
create table if not exists public.website_project_revisions (
    id uuid primary key default gen_random_uuid(),
    project_id uuid not null references public.website_projects(id) on delete cascade,
    owner_id uuid not null references auth.users(id) on delete cascade,
    request_id text,
    prompt text not null,
    summary text not null default '',
    added_files jsonb not null default '[]'::jsonb,
    modified_files jsonb not null default '[]'::jsonb,
    deleted_files jsonb not null default '[]'::jsonb,
    status text not null default 'SUCCESS',
    created_at timestamptz not null default now()
);

create index if not exists website_revisions_project_created_idx
    on public.website_project_revisions(project_id, created_at desc);

alter table public.website_project_revisions enable row level security;

create policy "website_revisions_select_own" on public.website_project_revisions
    for select to authenticated using (
        auth.uid() = owner_id and exists (
            select 1 from public.website_projects p
            where p.id = project_id and p.owner_id = auth.uid()
        )
    );
create policy "website_revisions_insert_own" on public.website_project_revisions
    for insert to authenticated with check (
        auth.uid() = owner_id and exists (
            select 1 from public.website_projects p
            where p.id = project_id and p.owner_id = auth.uid()
        )
    );
create policy "website_revisions_delete_own" on public.website_project_revisions
    for delete to authenticated using (auth.uid() = owner_id);

-- 4. Generated Images linked to Conversations
create table if not exists public.generated_images (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    conversation_id uuid references public.conversations(id) on delete set null,
    prompt text not null,
    revised_prompt text,
    model_key text not null default 'image-generator',
    storage_path text not null,
    width integer,
    height integer,
    created_at timestamptz not null default now()
);

create index if not exists generated_images_owner_created_idx
    on public.generated_images(owner_id, created_at desc);

alter table public.generated_images enable row level security;

create policy "generated_images_select_own" on public.generated_images
    for select to authenticated using (auth.uid() = owner_id);
create policy "generated_images_insert_own" on public.generated_images
    for insert to authenticated with check (auth.uid() = owner_id);
create policy "generated_images_delete_own" on public.generated_images
    for delete to authenticated using (auth.uid() = owner_id);

-- 5. Model Usage & Routing Audit
create table if not exists public.model_usage (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references auth.users(id) on delete cascade,
    model_key text not null,
    intent_type text not null,
    request_id text,
    usage_metadata jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now()
);

create index if not exists model_usage_owner_created_idx
    on public.model_usage(owner_id, created_at desc);

alter table public.model_usage enable row level security;

create policy "model_usage_select_own" on public.model_usage
    for select to authenticated using (auth.uid() = owner_id);
create policy "model_usage_insert_own" on public.model_usage
    for insert to authenticated with check (auth.uid() = owner_id);
