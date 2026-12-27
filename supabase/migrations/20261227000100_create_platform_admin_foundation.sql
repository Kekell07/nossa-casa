create schema if not exists private;
revoke all on schema private from public, anon, authenticated;
grant usage on schema private to service_role;

create table if not exists private.platform_admins (
  user_id uuid primary key references auth.users(id) on delete cascade,
  role text not null default 'owner'
    check (role in ('owner', 'admin', 'finance', 'support')),
  active boolean not null default true,
  created_by uuid references auth.users(id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  last_access_at timestamptz
);
alter table private.platform_admins enable row level security;
revoke all on private.platform_admins from public, anon, authenticated;
grant select, insert, update, delete on private.platform_admins to service_role;

create table if not exists private.platform_admin_audit_log (
  id uuid primary key default gen_random_uuid(),
  actor_user_id uuid references auth.users(id) on delete set null,
  action text not null,
  resource_type text,
  resource_id text,
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists platform_admin_audit_created_at_idx
  on private.platform_admin_audit_log (created_at desc);
create index if not exists platform_admin_audit_actor_idx
  on private.platform_admin_audit_log (actor_user_id, created_at desc);
alter table private.platform_admin_audit_log enable row level security;
revoke all on private.platform_admin_audit_log from public, anon, authenticated;
grant select, insert on private.platform_admin_audit_log to service_role;

create table if not exists private.admin_cost_entries (
  id uuid primary key default gen_random_uuid(),
  description text not null check (length(trim(description)) between 2 and 240),
  category text not null check (category in ('infrastructure','platform','domain','email','notifications','tools','taxes','accounting','other')),
  amount_minor bigint not null check (amount_minor >= 0),
  currency_code text not null default 'BRL' check (currency_code = 'BRL'),
  effective_on date not null default current_date,
  recurrence text not null default 'one_time' check (recurrence in ('one_time','monthly','annual')),
  source text not null default 'manual' check (source in ('manual','import','integration')),
  notes text,
  active boolean not null default true,
  created_by uuid references auth.users(id) on delete set null,
  updated_by uuid references auth.users(id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists admin_cost_entries_effective_on_idx
  on private.admin_cost_entries (effective_on desc);
create index if not exists admin_cost_entries_category_idx
  on private.admin_cost_entries (category, active);
alter table private.admin_cost_entries enable row level security;
revoke all on private.admin_cost_entries from public, anon, authenticated;
grant select, insert, update, delete on private.admin_cost_entries to service_role;

comment on schema private is 'Dados internos administrativos, não expostos pela Data API.';
comment on table private.platform_admins is 'Papéis administrativos do produto Nossa Casa. Não confundir com household_members.role.';
comment on table private.platform_admin_audit_log is 'Trilha de auditoria das ações administrativas.';
comment on table private.admin_cost_entries is 'Lançamentos internos de custos operacionais do produto.';