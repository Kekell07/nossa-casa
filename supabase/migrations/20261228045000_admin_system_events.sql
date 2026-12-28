create table if not exists public.admin_system_events (
  id bigint generated always as identity primary key,
  severity text not null default 'info' check (severity in ('info','warning','error','critical')),
  component text not null check (length(trim(component)) between 1 and 80),
  event_name text not null check (length(trim(event_name)) between 1 and 100),
  message text not null check (length(trim(message)) between 1 and 1000),
  context jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists admin_system_events_created_idx on public.admin_system_events(created_at desc);
alter table public.admin_system_events enable row level security;
revoke all on public.admin_system_events from public,anon,authenticated;
grant all on public.admin_system_events to service_role;
grant usage, select on sequence public.admin_system_events_id_seq to service_role;