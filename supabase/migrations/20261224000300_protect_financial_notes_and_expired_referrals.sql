-- Protect private per-member financial notes and reject expired household referrals.
-- Members still read the shared income fields needed for proportional contributions.
revoke select on table public.household_member_financial_profiles from authenticated;
grant select (
  household_id,
  user_id,
  monthly_income_minor,
  distributable_income_minor,
  currency_code,
  updated_by,
  created_at,
  updated_at
) on table public.household_member_financial_profiles to authenticated;

-- A registered referral can only be approved while its original invitation is valid.
create or replace function public.approve_household_referral(target_invite uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  invite_row public.household_invites%rowtype;
  plan text;
  capacity integer;
  extra_seats integer;
  current_count integer;
begin
  select * into invite_row
  from public.household_invites hi
  where hi.id = target_invite
    and hi.status = 'registered'
    and hi.expires_at > now()
  for update;

  if not found then raise exception 'referral_not_found_or_expired'; end if;
  if not private.is_household_admin(invite_row.household_id) then
    raise exception 'admin_required';
  end if;
  if invite_row.accepted_by is null then
    raise exception 'referral_user_missing';
  end if;

  perform 1 from public.households h
  where h.id = invite_row.household_id
  for update;

  select h.plan_code into plan
  from public.households h
  where h.id = invite_row.household_id;

  capacity := case plan when 'casal' then 2 when 'familia' then 4 else 1 end;

  select coalesce(sum(e.quantity), 0)::integer into extra_seats
  from public.entitlements e
  join public.store_transactions st
    on st.id = e.source_transaction_id and st.status = 'verified'
  join public.store_products sp
    on sp.id = st.product_id and sp.product_kind = 'seat_addon'
  where e.household_id = invite_row.household_id
    and e.entitlement_code = 'shared_household'
    and e.active
    and e.revoked_at is null
    and (e.ends_at is null or e.ends_at > now());

  select count(*) into current_count
  from public.household_members hm
  where hm.household_id = invite_row.household_id
    and hm.status = 'active';

  if current_count >= capacity + extra_seats then
    raise exception 'household_capacity_reached';
  end if;

  if exists (
    select 1
    from public.household_members hm
    where hm.user_id = invite_row.accepted_by
      and hm.status = 'active'
      and hm.household_id <> invite_row.household_id
  ) then
    raise exception 'already_in_another_household';
  end if;

  insert into public.household_members (
    household_id, user_id, role, status, joined_at
  )
  values (
    invite_row.household_id, invite_row.accepted_by, 'member', 'active', now()
  )
  on conflict (household_id, user_id)
  do update set role = 'member', status = 'active', joined_at = now();

  update public.household_invites
  set status = 'accepted'
  where id = invite_row.id;
end;
$$;

revoke all on function public.approve_household_referral(uuid) from public, anon;
grant execute on function public.approve_household_referral(uuid) to authenticated;
