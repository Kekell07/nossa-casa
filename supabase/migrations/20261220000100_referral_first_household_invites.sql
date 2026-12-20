-- Referral-first invitations: free households can invite app users without reserving a family seat.
alter table public.household_invites
  drop constraint if exists household_invites_status_check;
alter table public.household_invites
  add constraint household_invites_status_check
  check (status in ('pending','registered','accepted','revoked','expired'));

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
  pending_count integer;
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

  select count(*) into pending_count from public.household_invites hi
  where hi.household_id = target_household and hi.status = 'pending' and hi.expires_at > now();

  -- Individual plan invitations are referral-only: they do not reserve a seat.
  if plan = 'individual' then
    if pending_count >= 20 then raise exception 'invite_limit_reached'; end if;
  else
    select
      (select count(*) from public.household_members hm
        where hm.household_id = target_household and hm.status = 'active')
      + pending_count
    into occupied;
    if occupied >= base_seats + extra_seats then raise exception 'household_capacity_reached'; end if;
  end if;

  if invite_kind = 'email' and exists (
    select 1 from public.household_invites hi
    where hi.household_id = target_household and hi.status in ('pending','registered')
      and hi.expires_at > now() and lower(hi.invited_email) = lower(trim(target_email))
  ) then raise exception 'pending_invite_exists'; end if;

  token_value := replace(gen_random_uuid()::text,'-','') || replace(gen_random_uuid()::text,'-','');
  insert into public.household_invites(household_id,invite_type,invited_email,token_hash,invited_by,expires_at)
  values(target_household,invite_kind,nullif(lower(trim(target_email)),''),encode(sha256(convert_to(token_value,'UTF8')),'hex'),caller,expiry)
  returning id into invite_row_id;
  return query select invite_row_id, token_value, expiry;
end;
$$;

drop function if exists public.accept_household_invite(text);
create function public.accept_household_invite(invite_token text)
returns table(result text)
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
  if exists(select 1 from public.household_members hm
      where hm.household_id=invite_row.household_id and hm.user_id=caller and hm.status='active') then
    raise exception 'already_a_member';
  end if;
  if exists(select 1 from public.household_members hm
      where hm.user_id=caller and hm.status='active' and hm.household_id<>invite_row.household_id) then
    raise exception 'already_in_another_household';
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

  if current_count >= capacity + extra_seats then
    update public.household_invites
      set status='registered', accepted_by=caller, accepted_at=now()
      where id=invite_row.id;
    return query select 'registered'::text;
    return;
  end if;

  if exists(select 1 from public.household_members hm where hm.user_id=caller and hm.status='active' and hm.household_id<>invite_row.household_id) then
    raise exception 'already_in_another_household';
  end if;

  insert into public.household_members(household_id,user_id,role,status,joined_at)
  values(invite_row.household_id,caller,'member','active',now())
  on conflict(household_id,user_id) do update set role='member',status='active',joined_at=now();
  update public.household_invites set status='accepted',accepted_by=caller,accepted_at=now() where id=invite_row.id;
  return query select 'joined'::text;
end;
$$;

create or replace function public.approve_household_referral(target_invite uuid)
returns void
language plpgsql security definer
set search_path = ''
as $$
declare
  invite_row public.household_invites%rowtype;
  plan text;
  capacity integer;
  extra_seats integer;
  current_count integer;
begin
  select * into invite_row from public.household_invites hi
  where hi.id=target_invite and hi.status='registered'
  for update;
  if not found then raise exception 'referral_not_found'; end if;
  if not private.is_household_admin(invite_row.household_id) then raise exception 'admin_required'; end if;
  if invite_row.accepted_by is null then raise exception 'referral_user_missing'; end if;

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
  if exists(select 1 from public.household_members hm where hm.user_id=invite_row.accepted_by and hm.status='active' and hm.household_id<>invite_row.household_id) then
    raise exception 'already_in_another_household';
  end if;

  insert into public.household_members(household_id,user_id,role,status,joined_at)
  values(invite_row.household_id,invite_row.accepted_by,'member','active',now())
  on conflict(household_id,user_id) do update set role='member',status='active',joined_at=now();
  update public.household_invites set status='accepted' where id=invite_row.id;
end;
$$;

revoke all on function public.create_household_invite(uuid,text,text) from public, anon;
revoke all on function public.accept_household_invite(text) from public, anon;
revoke all on function public.approve_household_referral(uuid) from public, anon;
grant execute on function public.create_household_invite(uuid,text,text) to authenticated;
grant execute on function public.accept_household_invite(text) to authenticated;
grant execute on function public.approve_household_referral(uuid) to authenticated;
