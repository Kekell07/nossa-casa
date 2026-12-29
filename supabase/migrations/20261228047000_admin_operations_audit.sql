create table if not exists public.admin_operations_audit (
  id bigint generated always as identity primary key,
  actor_user_id uuid references auth.users(id) on delete set null,
  actor_role text not null check (actor_role in ('owner','admin','finance','support','viewer')),
  action text not null check (length(trim(action)) between 2 and 80),
  resource_type text not null check (length(trim(resource_type)) between 2 and 80),
  resource_id text,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists admin_operations_audit_created_idx on public.admin_operations_audit(created_at desc);
create index if not exists admin_operations_audit_actor_idx on public.admin_operations_audit(actor_user_id,created_at desc);
alter table public.admin_operations_audit enable row level security;
revoke all on public.admin_operations_audit from public,anon,authenticated;
grant all on public.admin_operations_audit to service_role;
grant usage,select on sequence public.admin_operations_audit_id_seq to service_role;