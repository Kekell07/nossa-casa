-- Nossa Casa: secure commerce and household entitlement foundation.
-- Apply only after creating the Supabase project and reviewing this schema.
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;
grant usage on schema private to authenticated;

create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  display_name text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.households (
  id uuid primary key default gen_random_uuid(),
  owner_user_id uuid not null references auth.users(id) on delete restrict,
  name text not null default 'Minha casa',
  plan_code text not null default 'individual'
    check (plan_code in ('individual','casal','familia')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.household_members (
  household_id uuid not null references public.households(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  role text not null check (role in ('admin','member')),
  status text not null default 'active' check (status in ('invited','active','removed')),
  joined_at timestamptz,
  created_at timestamptz not null default now(),
  primary key (household_id, user_id)
);
create index if not exists household_members_user_idx
  on public.household_members(user_id, status);

create table if not exists public.store_products (
  id text primary key,
  plan_code text not null check (plan_code in ('casal','familia')),
  store text not null check (store in ('google_play','app_store')),
  purchase_type text not null default 'non_consumable'
    check (purchase_type in ('non_consumable','consumable')),
  seats_included integer not null check (seats_included >= 2),
  active boolean not null default false,
  created_at timestamptz not null default now()
);

create table if not exists public.payment_attempts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete restrict,
  household_id uuid not null references public.households(id) on delete restrict,
  store text not null check (store in ('google_play','app_store','web_pix')),
  product_id text not null references public.store_products(id),
  status text not null default 'pending'
    check (status in ('pending','approved','rejected','cancelled','refunded','revoked','review_required')),
  idempotency_key text not null unique,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.store_transactions (
  id uuid primary key default gen_random_uuid(),
  store text not null check (store in ('google_play','app_store','web_pix')),
  product_id text not null references public.store_products(id),
  user_id uuid not null references auth.users(id) on delete restrict,
  household_id uuid not null references public.households(id) on delete restrict,
  payment_attempt_id uuid references public.payment_attempts(id),
  store_transaction_id text,
  original_transaction_id text,
  purchase_token text,
  order_id text,
  status text not null check (status in ('pending','verified','refunded','revoked','rejected','review_required')),
  verified_at timestamptz,
  refunded_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique(store, store_transaction_id),
  unique(store, purchase_token)
);
create index if not exists store_transactions_household_idx
  on public.store_transactions(household_id, created_at desc);

create table if not exists public.entitlements (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  entitlement_code text not null check (entitlement_code in ('shared_household','premium_features','ad_free')),
  quantity integer not null default 1 check (quantity >= 1),
  source_transaction_id uuid not null references public.store_transactions(id) on delete restrict,
  active boolean not null default true,
  starts_at timestamptz not null default now(),
  ends_at timestamptz,
  revoked_at timestamptz,
  created_at timestamptz not null default now(),
  unique(household_id, entitlement_code, source_transaction_id)
);
create index if not exists entitlements_household_active_idx
  on public.entitlements(household_id, entitlement_code) where active;

-- Durable idempotency ledger. Provider events are never trusted merely because
-- a client supplied an event ID; the Edge Function must verify provider authenticity.
create table if not exists public.provider_events (
  id uuid primary key default gen_random_uuid(),
  store text not null check (store in ('google_play','app_store','web_pix')),
  provider_event_id text not null,
  event_type text not null,
  processing_status text not null default 'received'
    check (processing_status in ('received','processing','processed','retry','rejected')),
  received_at timestamptz not null default now(),
  processed_at timestamptz,
  last_error_code text,
  unique(store, provider_event_id)
);

create or replace function private.is_household_member(target_household uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.household_members hm
    where hm.household_id = target_household
      and hm.user_id = (select auth.uid())
      and hm.status = 'active'
  );
$$;

create or replace function private.is_household_admin(target_household uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.household_members hm
    where hm.household_id = target_household
      and hm.user_id = (select auth.uid())
      and hm.role = 'admin'
      and hm.status = 'active'
  );
$$;

revoke all on function private.is_household_member(uuid) from public, anon;
revoke all on function private.is_household_admin(uuid) from public, anon;
grant execute on function private.is_household_member(uuid) to authenticated;
grant execute on function private.is_household_admin(uuid) to authenticated;

alter table public.profiles enable row level security;
alter table public.households enable row level security;
alter table public.household_members enable row level security;
alter table public.store_products enable row level security;
alter table public.payment_attempts enable row level security;
alter table public.store_transactions enable row level security;
alter table public.entitlements enable row level security;
alter table public.provider_events enable row level security;

grant select, insert, update on public.profiles to authenticated;
grant select on public.households, public.household_members, public.store_products, public.entitlements to authenticated;
grant select on public.payment_attempts, public.store_transactions to authenticated;

create policy "profile owner reads own profile" on public.profiles
for select to authenticated using (user_id = (select auth.uid()));
create policy "profile owner inserts own profile" on public.profiles
for insert to authenticated with check (user_id = (select auth.uid()));
create policy "profile owner updates own profile" on public.profiles
for update to authenticated using (user_id = (select auth.uid()))
with check (user_id = (select auth.uid()));

create policy "members read their households" on public.households
for select to authenticated using (private.is_household_member(id));
create policy "members read household membership" on public.household_members
for select to authenticated using (private.is_household_member(household_id));

create policy "authenticated read active store products" on public.store_products
for select to authenticated using (active = true);

create policy "buyer reads own payment attempts" on public.payment_attempts
for select to authenticated using (user_id = (select auth.uid()));
create policy "buyer reads own store transactions" on public.store_transactions
for select to authenticated using (user_id = (select auth.uid()));
create policy "household members read entitlements" on public.entitlements
for select to authenticated using (private.is_household_member(household_id));

-- No client INSERT/UPDATE/DELETE policies for payment_attempts, store_transactions,
-- entitlements, or provider_events. Only trusted server-side code may write them.
revoke all on public.payment_attempts, public.store_transactions,
  public.entitlements, public.provider_events from anon, authenticated;
grant select on public.payment_attempts, public.store_transactions, public.entitlements to authenticated;


-- Signup provisioning: create only a profile before email verification.
-- A household is created later by ensure_personal_household(), which checks auth.users.email_confirmed_at.
create or replace function private.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.profiles (user_id, display_name)
  values (
    new.id,
    nullif(coalesce(new.raw_user_meta_data ->> 'full_name', new.raw_user_meta_data ->> 'name'), '')
  )
  on conflict (user_id) do nothing;
  return new;
end;
$$;
revoke all on function private.handle_new_user() from public, anon, authenticated;
drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function private.handle_new_user();

create or replace function private.ensure_personal_household()
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  current_user_id uuid := (select auth.uid());
  confirmed_at timestamptz;
  result_id uuid;
begin
  if current_user_id is null then
    raise exception 'authentication_required' using errcode = '28000';
  end if;
  select u.email_confirmed_at into confirmed_at from auth.users u where u.id = current_user_id;
  if confirmed_at is null then
    raise exception 'email_confirmation_required' using errcode = '42501';
  end if;
  select h.id into result_id from public.households h
  where h.owner_user_id = current_user_id order by h.created_at limit 1;
  if result_id is null then
    insert into public.households(owner_user_id, name, plan_code)
    values(current_user_id, 'Minha casa', 'individual') returning id into result_id;
    insert into public.household_members(household_id, user_id, role, status, joined_at)
    values(result_id, current_user_id, 'admin', 'active', now());
  end if;
  return result_id;
end;
$$;
revoke all on function private.ensure_personal_household() from public, anon;
grant execute on function private.ensure_personal_household() to authenticated;

create or replace function public.ensure_personal_household()
returns uuid
language sql
security invoker
set search_path = ''
as $$
  select private.ensure_personal_household();
$$;
revoke all on function public.ensure_personal_household() from public, anon;
grant execute on function public.ensure_personal_household() to authenticated;

-- Product catalog supports native store products and optional web checkout.
alter table public.store_products
  drop constraint if exists store_products_store_check,
  drop constraint if exists store_products_seats_included_check,
  drop constraint if exists store_products_plan_code_check;
alter table public.store_products alter column plan_code drop not null;
alter table public.store_products
  add column if not exists product_kind text not null default 'plan'
    check (product_kind in ('plan','seat_addon')),
  add column if not exists amount_minor integer,
  add column if not exists currency text;
alter table public.store_products
  add constraint store_products_store_check
    check (store in ('google_play','app_store','web_pix')),
  add constraint store_products_seats_included_check
    check (seats_included >= 1),
  add constraint store_products_plan_code_check
    check (
      (product_kind = 'plan' and plan_code in ('casal','familia'))
      or (product_kind = 'seat_addon' and plan_code is null)
    ),
  add constraint store_products_amount_minor_check
    check (amount_minor is null or amount_minor >= 0),
  add constraint store_products_currency_check
    check (currency is null or currency ~ '^[A-Z]{3}$');

-- Cover foreign-key lookups used by household and payment operations.
create index if not exists households_owner_user_idx on public.households(owner_user_id);
create index if not exists payment_attempts_household_idx on public.payment_attempts(household_id);
create index if not exists payment_attempts_product_idx on public.payment_attempts(product_id);
create index if not exists payment_attempts_user_idx on public.payment_attempts(user_id);
create index if not exists store_transactions_payment_attempt_idx on public.store_transactions(payment_attempt_id);
create index if not exists store_transactions_product_idx on public.store_transactions(product_id);
create index if not exists store_transactions_user_idx on public.store_transactions(user_id);
create index if not exists entitlements_source_transaction_idx on public.entitlements(source_transaction_id);


-- Household invitations. Kept in sync with supabase/migrations/20261217000000_household_invites.sql.
-- Secure household invitations: one-time tokens, reserved capacity, and admin-only management.
create table if not exists public.household_invites (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  invite_type text not null check (invite_type in ('email','link')),
  invited_email text,
  token_hash text not null unique,
  invited_by uuid not null references auth.users(id) on delete restrict,
  status text not null default 'pending' check (status in ('pending','accepted','revoked','expired')),
  expires_at timestamptz not null,
  accepted_by uuid references auth.users(id) on delete set null,
  accepted_at timestamptz,
  created_at timestamptz not null default now(),
  check ((invite_type = 'email' and invited_email is not null) or (invite_type = 'link' and invited_email is null))
);
create index if not exists household_invites_household_status_idx
  on public.household_invites(household_id, status, expires_at);
create index if not exists household_invites_email_idx
  on public.household_invites(lower(invited_email)) where status = 'pending';

alter table public.household_invites enable row level security;
revoke all on public.household_invites from anon, authenticated;
grant select on public.household_invites to authenticated;
create policy "household admins and members read invites"
on public.household_invites for select to authenticated
using (private.is_household_member(household_id));

create or replace function public.create_household_invite(
  target_household uuid,
  invite_kind text,
  target_email text default null
) returns table(invite_id uuid, invite_token text, expires_at timestamptz)
language plpgsql security definer
set search_path = ''
as $$
declare
  caller uuid := auth.uid();
  plan text;
  base_seats integer;
  extra_seats integer;
  occupied integer;
  token_value text;
  invite_row_id uuid;
  expiry timestamptz := now() + interval '7 days';
begin
  if caller is null then raise exception 'authentication_required'; end if;
  if not private.is_household_admin(target_household) then raise exception 'admin_required'; end if;
  if invite_kind not in ('email','link') then raise exception 'invalid_invite_type'; end if;
  if invite_kind = 'email' and (target_email is null or length(trim(target_email)) < 5 or position('@' in target_email) < 2) then
    raise exception 'valid_email_required';
  end if;
  if invite_kind = 'link' then target_email := null; end if;

  select h.plan_code into plan from public.households h where h.id = target_household for update;
  base_seats := case plan when 'casal' then 2 when 'familia' then 4 else 1 end;
  select coalesce(sum(e.quantity),0)::integer into extra_seats
  from public.entitlements e
  join public.store_transactions st on st.id = e.source_transaction_id and st.status = 'verified'
  join public.store_products sp on sp.id = st.product_id and sp.product_kind = 'seat_addon'
  where e.household_id = target_household and e.entitlement_code = 'shared_household'
    and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at > now());
  select
    (select count(*) from public.household_members hm
      where hm.household_id = target_household and hm.status = 'active')
    +
    (select count(*) from public.household_invites hi
      where hi.household_id = target_household and hi.status = 'pending' and hi.expires_at > now())
  into occupied;
  if occupied >= base_seats + extra_seats then raise exception 'household_capacity_reached'; end if;

  if invite_kind = 'email' and exists (
    select 1 from public.household_invites hi
    where hi.household_id = target_household and hi.status = 'pending'
      and hi.expires_at > now() and lower(hi.invited_email) = lower(trim(target_email))
  ) then raise exception 'pending_invite_exists'; end if;

  token_value := replace(gen_random_uuid()::text,'-','') || replace(gen_random_uuid()::text,'-','');
  insert into public.household_invites(household_id,invite_type,invited_email,token_hash,invited_by,expires_at)
  values(target_household,invite_kind,nullif(lower(trim(target_email)),''),encode(sha256(convert_to(token_value,'UTF8')),'hex'),caller,expiry)
  returning id into invite_row_id;
  return query select invite_row_id, token_value, expiry;
end;
$$;

create or replace function public.accept_household_invite(invite_token text)
returns uuid
language plpgsql security definer
set search_path = ''
as $$
declare
  caller uuid := auth.uid();
  caller_email text;
  invite_row public.household_invites%rowtype;
  current_count integer;
  plan text;
  capacity integer;
  extra_seats integer;
begin
  if caller is null then raise exception 'authentication_required'; end if;
  select lower(u.email) into caller_email from auth.users u where u.id = caller and u.email_confirmed_at is not null;
  if caller_email is null then raise exception 'confirmed_email_required'; end if;

  select * into invite_row from public.household_invites hi
  where hi.token_hash = encode(sha256(convert_to(invite_token,'UTF8')),'hex')
  for update;
  if not found then raise exception 'invite_not_found'; end if;
  if invite_row.status <> 'pending' then raise exception 'invite_not_pending'; end if;
  if invite_row.expires_at <= now() then
    update public.household_invites set status='expired' where id=invite_row.id;
    raise exception 'invite_expired';
  end if;
  if invite_row.invite_type='email' and lower(invite_row.invited_email) <> caller_email then
    raise exception 'invite_email_mismatch';
  end if;

  perform 1 from public.households h where h.id=invite_row.household_id for update;
  select h.plan_code into plan from public.households h where h.id=invite_row.household_id;
  capacity := case plan when 'casal' then 2 when 'familia' then 4 else 1 end;
  select coalesce(sum(e.quantity),0)::integer into extra_seats
  from public.entitlements e
  join public.store_transactions st on st.id=e.source_transaction_id and st.status='verified'
  join public.store_products sp on sp.id=st.product_id and sp.product_kind='seat_addon'
  where e.household_id=invite_row.household_id and e.entitlement_code='shared_household'
    and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now());
  select count(*) into current_count from public.household_members hm
    where hm.household_id=invite_row.household_id and hm.status='active';
  if current_count >= capacity + extra_seats then raise exception 'household_capacity_reached'; end if;
  if exists(select 1 from public.household_members hm where hm.user_id=caller and hm.status='active' and hm.household_id<>invite_row.household_id) then
    raise exception 'already_in_another_household';
  end if;

  insert into public.household_members(household_id,user_id,role,status,joined_at)
  values(invite_row.household_id,caller,'member','active',now())
  on conflict(household_id,user_id) do update set role='member',status='active',joined_at=now();
  update public.household_invites set status='accepted',accepted_by=caller,accepted_at=now() where id=invite_row.id;
  return invite_row.household_id;
end;
$$;

create or replace function public.revoke_household_invite(invite_id uuid)
returns void
language plpgsql security definer
set search_path = ''
as $$
begin
  update public.household_invites hi set status='revoked'
  where hi.id=invite_id and hi.status='pending'
    and private.is_household_admin(hi.household_id);
  if not found then raise exception 'invite_not_found_or_not_allowed'; end if;
end;
$$;

revoke all on function public.create_household_invite(uuid,text,text) from public, anon;
revoke all on function public.accept_household_invite(text) from public, anon;
revoke all on function public.revoke_household_invite(uuid) from public, anon;
grant execute on function public.create_household_invite(uuid,text,text) to authenticated;
grant execute on function public.accept_household_invite(text) to authenticated;
grant execute on function public.revoke_household_invite(uuid) to authenticated;


-- Prevent role changes when an already-active member follows an invitation.
create or replace function public.accept_household_invite(invite_token text)
returns uuid
language plpgsql security definer
set search_path = ''
as $$
declare
  caller uuid := auth.uid();
  caller_email text;
  invite_row public.household_invites%rowtype;
  current_count integer;
  plan text;
  capacity integer;
  extra_seats integer;
begin
  if caller is null then raise exception 'authentication_required'; end if;
  select lower(u.email) into caller_email from auth.users u where u.id = caller and u.email_confirmed_at is not null;
  if caller_email is null then raise exception 'confirmed_email_required'; end if;

  select * into invite_row from public.household_invites hi
  where hi.token_hash = encode(sha256(convert_to(invite_token,'UTF8')),'hex')
  for update;
  if not found then raise exception 'invite_not_found'; end if;
  if invite_row.status <> 'pending' then raise exception 'invite_not_pending'; end if;
  if invite_row.expires_at <= now() then
    update public.household_invites set status='expired' where id=invite_row.id;
    raise exception 'invite_expired';
  end if;
  if invite_row.invite_type='email' and lower(invite_row.invited_email) <> caller_email then
    raise exception 'invite_email_mismatch';
  end if;

  perform 1 from public.households h where h.id=invite_row.household_id for update;
  if exists(select 1 from public.household_members hm
      where hm.household_id=invite_row.household_id and hm.user_id=caller and hm.status='active') then
    raise exception 'already_a_member';
  end if;
  if exists(select 1 from public.household_members hm
      where hm.user_id=caller and hm.status='active' and hm.household_id<>invite_row.household_id) then
    raise exception 'already_in_another_household';
  end if;

  select h.plan_code into plan from public.households h where h.id=invite_row.household_id;
  capacity := case plan when 'casal' then 2 when 'familia' then 4 else 1 end;
  select coalesce(sum(e.quantity),0)::integer into extra_seats
  from public.entitlements e
  join public.store_transactions st on st.id=e.source_transaction_id and st.status='verified'
  join public.store_products sp on sp.id=st.product_id and sp.product_kind='seat_addon'
  where e.household_id=invite_row.household_id and e.entitlement_code='shared_household'
    and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now());
  select count(*) into current_count from public.household_members hm
    where hm.household_id=invite_row.household_id and hm.status='active';
  if current_count >= capacity + extra_seats then raise exception 'household_capacity_reached'; end if;

  insert into public.household_members(household_id,user_id,role,status,joined_at)
  values(invite_row.household_id,caller,'member','active',now())
  on conflict(household_id,user_id) do update set role='member',status='active',joined_at=now();
  update public.household_invites set status='accepted',accepted_by=caller,accepted_at=now() where id=invite_row.id;
  return invite_row.household_id;
end;
$$;

-- Admin-only member removal.
create or replace function public.remove_household_member(target_household uuid, target_user uuid)
returns void
language plpgsql security definer
set search_path = ''
as $$
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if not private.is_household_admin(target_household) then raise exception 'admin_required'; end if;
  if target_user = auth.uid() then raise exception 'cannot_remove_self'; end if;
  if exists(select 1 from public.households h where h.id=target_household and h.owner_user_id=target_user) then
    raise exception 'cannot_remove_household_owner';
  end if;
  update public.household_members hm
  set status='removed'
  where hm.household_id=target_household and hm.user_id=target_user and hm.status='active';
  if not found then raise exception 'active_member_not_found'; end if;
end;
$$;
revoke all on function public.remove_household_member(uuid,uuid) from public, anon;
grant execute on function public.remove_household_member(uuid,uuid) to authenticated;