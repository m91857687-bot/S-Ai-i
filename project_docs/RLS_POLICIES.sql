-- DRAFT ONLY. Do not execute before tables/columns exist.
alter table public.profiles enable row level security;
alter table public.conversations enable row level security;
alter table public.messages enable row level security;
alter table public.website_projects enable row level security;
alter table public.generated_images enable row level security;
alter table public.user_settings enable row level security;
alter table public.model_usage enable row level security;
-- Add per-table policies using auth.uid() = owner_id (or id for profiles)
-- in the matching USING and WITH CHECK clauses after reviewing the final schema.
