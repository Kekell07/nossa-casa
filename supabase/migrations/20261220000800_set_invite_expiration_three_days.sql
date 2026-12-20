create or replace function public.create_household_invite(
  target_household uuid,
  invite_kind text,
  target_email text default null
)
returns table(invite_id uuid, invite_token text, expires_at timestamptz)
language plpgsql
security definer
set search_path=''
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
  expiry timestamptz := now() + interval '3 days';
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

revoke all on function public.create_household_invite(uuid,text,text) from public,anon;
grant execute on function public.create_household_invite(uuid,text,text) to authenticated;
