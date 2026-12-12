-- S AI V7: explicit controller file-generation metadata.
-- Run after 0005_sai_server_memory_runs.sql.

alter table if exists public.sai_task_runs
  add column if not exists operation text,
  add column if not exists output_format text,
  add column if not exists output_file_name text;

create index if not exists sai_task_runs_file_generation_idx
  on public.sai_task_runs(request_id, operation, output_format)
  where operation = 'GENERATE_FILE';
