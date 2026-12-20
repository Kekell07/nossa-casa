create or replace function public.accept_household_invite(invite_token text)
returns table(result text) language plpgsql security definer set search_path=''
as $$
declare caller uuid:=auth.uid(); caller_email text; invite_row public.household_invites%rowtype;
  current_count integer; plan text; capacity integer; extra_seats integer; owner_id uuid;
begin
  if caller is null then raise exception 'authentication_required'; end if;
  select lower(u.email) into caller_email from auth.users u
    where u.id=caller and u.email_confirmed_at is not null;
  if caller_email is null then raise exception 'confirmed_email_required'; end if;
  select * into invite_row from public.household_invites hi
    where hi.token_hash=encode(sha256(convert_to(invite_token,'UTF8')),'hex') for update;
  if not found then raise exception 'invite_not_found'; end if;
  if invite_row.status<>'pending' then raise exception 'invite_not_pending'; end if;
  if invite_row.expires_at<=now() then
    update public.household_invites set status='expired' where id=invite_row.id;
    raise exception 'invite_expired';
  end if;
  if invite_row.invite_type='email' and lower(invite_row.invited_email)<>caller_email then
    raise exception 'invite_email_mismatch';
  end if;
  select h.owner_user_id into owner_id from public.households h where h.id=invite_row.household_id;
  if exists(select 1 from public.household_member_blocks b
    where b.household_id=invite_row.household_id and b.user_id=caller)
    and not (invite_row.invite_type='email' and lower(coalesce(invite_row.invited_email,''))=caller_email
      and invite_row.invited_by=owner_id) then
    raise exception 'member_blocked_requires_owner_email_invite';
  end if;
  delete from public.household_member_blocks where household_id=invite_row.household_id and user_id=caller;
  if exists(select 1 from public.household_members hm
    where hm.household_id=invite_row.household_id and hm.user_id=caller and hm.status='active') then
    raise exception 'already_a_member';
  end if;
  perform 1 from public.households h where h.id=invite_row.household_id for update;
  select h.plan_code into plan from public.households h where h.id=invite_row.household_id;
  capacity:=case plan when 'casal' then 2 when 'familia' then 4 else 1 end;
  select coalesce(sum(e.quantity),0)::integer into extra_seats from public.entitlements e
    join public.store_transactions st on st.id=e.source_transaction_id and st.status='verified'
    join public.store_products sp on sp.id=st.product_id and sp.product_kind='seat_addon'
    where e.household_id=invite_row.household_id and e.entitlement_code='shared_household'
      and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now());
  select count(*) into current_count from public.household_members hm
    where hm.household_id=invite_row.household_id and hm.status='active';
  if current_count>=capacity+extra_seats then
    update public.household_invites set status='registered',accepted_by=caller,accepted_at=now()
      where id=invite_row.id;
    return query select 'registered'::text; return;
  end if;
  insert into public.household_members(household_id,user_id,role,status,joined_at)
    values(invite_row.household_id,caller,'member','active',now())
    on conflict(household_id,user_id) do update set role='member',status='active',joined_at=now();
  update public.household_invites set status='accepted',accepted_by=caller,accepted_at=now()
    where id=invite_row.id;
  return query select 'joined'::text;
end;
$$;

create or replace function public.approve_household_referral(target_invite uuid)
returns void language plpgsql security definer set search_path=''
as $$
declare invite_row public.household_invites%rowtype; plan text; capacity integer;
  extra_seats integer; current_count integer;
begin
  select * into invite_row from public.household_invites hi
    where hi.id=target_invite and hi.status='registered' for update;
  if not found then raise exception 'referral_not_found'; end if;
  if not private.is_household_admin(invite_row.household_id) then raise exception 'admin_required'; end if;
  if invite_row.accepted_by is null then raise exception 'referral_user_missing'; end if;
  if exists(select 1 from public.household_member_blocks b
    where b.household_id=invite_row.household_id and b.user_id=invite_row.accepted_by) then
    raise exception 'member_blocked_requires_owner_email_invite';
  end if;
  perform 1 from public.households h where h.id=invite_row.household_id for update;
  select h.plan_code into plan from public.households h where h.id=invite_row.household_id;
  capacity:=case plan when 'casal' then 2 when 'familia' then 4 else 1 end;
  select coalesce(sum(e.quantity),0)::integer into extra_seats from public.entitlements e
    join public.store_transactions st on st.id=e.source_transaction_id and st.status='verified'
    join public.store_products sp on sp.id=st.product_id and sp.product_kind='seat_addon'
    where e.household_id=invite_row.household_id and e.entitlement_code='shared_household'
      and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now());
  select count(*) into current_count from public.household_members hm
    where hm.household_id=invite_row.household_id and hm.status='active';
  if current_count>=capacity+extra_seats then raise exception 'household_capacity_reached'; end if;
  insert into public.household_members(household_id,user_id,role,status,joined_at)
    values(invite_row.household_id,invite_row.accepted_by,'member','active',now())
    on conflict(household_id,user_id) do update set role='member',status='active',joined_at=now();
  update public.household_invites set status='accepted' where id=invite_row.id;
end;
$$;
revoke all on function public.accept_household_invite(text) from public,anon;
revoke all on function public.approve_household_referral(uuid) from public,anon;
grant execute on function public.accept_household_invite(text) to authenticated;
grant execute on function public.approve_household_referral(uuid) to authenticated;