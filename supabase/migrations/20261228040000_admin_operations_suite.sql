-- Administrative operations suite: support, notifications, analytics, settings and finance ledger.
create table if not exists public.admin_support_tickets (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  subject text not null check (length(trim(subject)) between 4 and 180),
  status text not null default 'open' check (status in ('open','in_progress','waiting_user','resolved','closed')),
  priority text not null default 'normal' check (priority in ('low','normal','high','urgent')),
  assigned_admin uuid references auth.users(id) on delete set null,
  category text not null default 'general' check (category in ('general','billing','account','bug','suggestion','other')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  resolved_at timestamptz
);
create index if not exists admin_support_tickets_status_idx on public.admin_support_tickets(status, priority, updated_at desc);
create index if not exists admin_support_tickets_user_idx on public.admin_support_tickets(user_id, created_at desc);

create table if not exists public.admin_support_messages (
  id uuid primary key default gen_random_uuid(),
  ticket_id uuid not null references public.admin_support_tickets(id) on delete cascade,
  author_user_id uuid references auth.users(id) on delete set null,
  author_kind text not null check (author_kind in ('user','admin','system')),
  message text not null check (length(trim(message)) between 1 and 8000),
  created_at timestamptz not null default now()
);
create index if not exists admin_support_messages_ticket_idx on public.admin_support_messages(ticket_id, created_at);

create table if not exists public.admin_notification_campaigns (
  id uuid primary key default gen_random_uuid(),
  title text not null check (length(trim(title)) between 2 and 80),
  body text not null check (length(trim(body)) between 2 and 1000),
  audience text not null default 'all' check (audience in ('all','active_subscribers','new_users','inactive_users')),
  status text not null default 'draft' check (status in ('draft','scheduled','processing','sent','cancelled','failed')),
  scheduled_at timestamptz,
  created_by uuid references auth.users(id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  sent_at timestamptz,
  recipient_count integer not null default 0,
  constraint admin_campaign_schedule_required check (status <> 'scheduled' or scheduled_at is not null)
);
create index if not exists admin_notification_campaigns_schedule_idx on public.admin_notification_campaigns(status, scheduled_at);

create table if not exists public.admin_notification_recipients (
  id uuid primary key default gen_random_uuid(),
  campaign_id uuid not null references public.admin_notification_campaigns(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  notification_id uuid references public.notifications(id) on delete set null,
  status text not null default 'pending' check (status in ('pending','queued','delivered','failed')),
  created_at timestamptz not null default now(),
  unique(campaign_id,user_id)
);
create index if not exists admin_notification_recipients_campaign_idx on public.admin_notification_recipients(campaign_id,status);

create table if not exists public.admin_app_events (
  id bigint generated always as identity primary key,
  user_id uuid references auth.users(id) on delete set null,
  event_name text not null check (event_name ~ '^[a-z][a-z0-9_]{1,63}$'),
  occurred_at timestamptz not null default now(),
  metadata jsonb not null default '{}'::jsonb
);
create index if not exists admin_app_events_occurred_idx on public.admin_app_events(occurred_at desc);
create index if not exists admin_app_events_user_idx on public.admin_app_events(user_id, occurred_at desc);
create index if not exists admin_app_events_name_idx on public.admin_app_events(event_name, occurred_at desc);

create table if not exists public.admin_settings (
  setting_key text primary key check (setting_key ~ '^[a-z][a-z0-9_.-]{1,79}$'),
  setting_value jsonb not null default 'null'::jsonb,
  description text not null default '',
  updated_by uuid references auth.users(id) on delete set null,
  updated_at timestamptz not null default now()
);

create table if not exists public.admin_financial_imports (
  id uuid primary key default gen_random_uuid(),
  source_file text not null check (length(trim(source_file)) between 1 and 240),
  report_type text not null default 'google_play_earnings' check (report_type in ('google_play_earnings','google_play_sales','manual')),
  period_start date,
  period_end date,
  status text not null default 'imported' check (status in ('imported','reconciled','rejected')),
  row_count integer not null default 0,
  imported_by uuid references auth.users(id) on delete set null,
  imported_at timestamptz not null default now(),
  notes text,
  constraint admin_finance_period_valid check (period_start is null or period_end is null or period_end >= period_start)
);
create index if not exists admin_financial_imports_period_idx on public.admin_financial_imports(period_start desc, imported_at desc);

create table if not exists public.admin_financial_entries (
  id bigint generated always as identity primary key,
  import_id uuid not null references public.admin_financial_imports(id) on delete cascade,
  row_hash text not null,
  transaction_date date,
  order_id text,
  product_id text,
  description text,
  currency_code text not null default 'BRL' check (currency_code ~ '^[A-Z]{3}$'),
  gross_minor bigint not null default 0,
  fee_minor bigint not null default 0,
  tax_minor bigint not null default 0,
  refund_minor bigint not null default 0,
  net_minor bigint not null default 0,
  original_data jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  unique(import_id,row_hash)
);
create index if not exists admin_financial_entries_date_idx on public.admin_financial_entries(transaction_date desc);
create index if not exists admin_financial_entries_order_idx on public.admin_financial_entries(order_id);

-- These administrative tables are service-role-only. RLS remains enabled as defense in depth.
do $$
declare t text;
begin
  foreach t in array array[
    'admin_support_tickets','admin_support_messages','admin_notification_campaigns',
    'admin_notification_recipients','admin_app_events','admin_settings',
    'admin_financial_imports','admin_financial_entries'
  ] loop
    execute format('alter table public.%I enable row level security', t);
    execute format('revoke all on public.%I from public, anon, authenticated', t);
    execute format('grant all on public.%I to service_role', t);
  end loop;
end $$;
grant usage, select on all sequences in schema public to service_role;

-- Scheduled campaigns create in-app notifications. The existing notification trigger
-- hands each inserted notification to the Firebase push function.
create or replace function private.admin_dispatch_scheduled_campaigns()
returns void
language plpgsql
security definer
set search_path = ''
as $function$
declare
  c record;
  r record;
  v_notification_id uuid;
  v_total integer;
begin
  for c in
    select id, title, body, audience
    from public.admin_notification_campaigns
    where status = 'scheduled' and scheduled_at <= now()
    order by scheduled_at
    for update skip locked
    limit 5
  loop
    update public.admin_notification_campaigns
      set status = 'processing', updated_at = now()
      where id = c.id;

    insert into public.admin_notification_recipients(campaign_id,user_id,status)
    select c.id, u.id, 'pending'
    from auth.users u
    join public.profiles p on p.user_id = u.id
    where (u.banned_until is null or u.banned_until <= now())
      and (
        c.audience = 'all'
        or (c.audience = 'active_subscribers' and exists (
          select 1 from public.store_transactions st
          where st.user_id = u.id and st.subscription_status = 'active'
            and (st.expires_at is null or st.expires_at > now())
        ))
        or (c.audience = 'new_users' and u.created_at >= now() - interval '30 days')
        or (c.audience = 'inactive_users' and (u.last_sign_in_at is null or u.last_sign_in_at < now() - interval '30 days'))
      )
    on conflict (campaign_id,user_id) do nothing;

    for r in
      select id, user_id
      from public.admin_notification_recipients
      where campaign_id = c.id and notification_id is null and status = 'pending'
      order by created_at
      for update skip locked
    loop
      insert into public.notifications(user_id,category,event_type,title,body,data)
      values (
        r.user_id, 'system', 'admin_announcement', c.title, c.body,
        jsonb_build_object('campaign_id', c.id::text)
      )
      returning id into v_notification_id;

      update public.admin_notification_recipients
      set notification_id = v_notification_id, status = 'queued'
      where id = r.id;
    end loop;

    select count(*) into v_total
    from public.admin_notification_recipients
    where campaign_id = c.id;

    update public.admin_notification_campaigns
    set status = 'sent', sent_at = now(), recipient_count = v_total, updated_at = now()
    where id = c.id;
  end loop;

  update public.admin_notification_recipients r
  set status = 'delivered'
  from public.notifications n
  where r.notification_id = n.id and n.push_sent_at is not null and r.status = 'queued';
end;
$function$;
revoke all on function private.admin_dispatch_scheduled_campaigns() from public, anon, authenticated;
grant execute on function private.admin_dispatch_scheduled_campaigns() to service_role;

do $$
begin
  perform cron.unschedule(jobid) from cron.job where jobname = 'nossa-casa-admin-notification-campaigns';
  perform cron.schedule(
    'nossa-casa-admin-notification-campaigns',
    '* * * * *',
    'select private.admin_dispatch_scheduled_campaigns();'
  );
end $$;
