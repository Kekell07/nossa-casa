-- Personal invite codes and persistent re-entry blocks for Nossa Casa.
alter table public.profiles add column if not exists invite_code text;
create unique index if not exists profiles_invite_code_unique
  on public.profiles (upper(invite_code)) where invite_code is not null;

create table if not exists public.household_member_blocks (
  household_id uuid not null references public.households(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  blocked_by uuid not null references auth.users(id),
  blocked_at timestamptz not null default now(),
  primary key (household_id,user_id)
);
alter table public.household_member_blocks enable row level security;
revoke all on public.household_member_blocks from anon,authenticated;

create or replace function public.get_my_household_invite_code()
returns table(code text) language plpgsql security definer set search_path=''
as $$
declare caller uuid:=auth.uid(); existing_code text; candidate text;
  alphabet text:='ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; i integer; j integer;
begin
  if caller is null then raise exception 'authentication_required'; end if;
  select p.invite_code into existing_code from public.profiles p where p.user_id=caller;
  if existing_code is not null then return query select existing_code; return; end if;
  insert into public.profiles(user_id) values(caller) on conflict(user_id) do nothing;
  for i in 1..20 loop
    candidate:='';
    for j in 1..5 loop
      candidate:=candidate||substr(alphabet,(get_byte(gen_random_bytes(1),0)%length(alphabet))+1,1);
    end loop;
    begin
      update public.profiles set invite_code=candidate,updated_at=now()
        where user_id=caller and invite_code is null;
      if found then return query select candidate; return; end if;
      select p.invite_code into existing_code from public.profiles p where p.user_id=caller;
      if existing_code is not null then return query select existing_code; return; end if;
    exception when unique_violation then null;
    end;
  end loop;
  raise exception 'invite_code_generation_failed';
end;
$$;

create or replace function public.join_household_by_invite_code(invite_code_input text)
returns table(result text) language plpgsql security definer set search_path=''
as $$
declare caller uuid:=auth.uid(); caller_email text; owner_id uuid; target_household uuid;
  plan text; capacity integer; extra_seats integer; active_count integer; token_value text;
begin
  if caller is null then raise exception 'authentication_required'; end if;
  select lower(u.email) into caller_email from auth.users u
    where u.id=caller and u.email_confirmed_at is not null;
  if caller_email is null then raise exception 'confirmed_email_required'; end if;
  select p.user_id into owner_id from public.profiles p
    where upper(p.invite_code)=upper(trim(invite_code_input));
  if owner_id is null then raise exception 'invite_code_not_found'; end if;
  if owner_id=caller then raise exception 'cannot_join_own_household'; end if;
  select h.id,h.plan_code into target_household,plan from public.households h
    where h.owner_user_id=owner_id order by h.created_at desc limit 1 for update;
  if target_household is null then raise exception 'household_not_found'; end if;
  if exists(select 1 from public.household_member_blocks b
    where b.household_id=target_household and b.user_id=caller) then
    raise exception 'member_blocked_requires_owner_email_invite';
  end if;
  if exists(select 1 from public.household_members hm
    where hm.household_id=target_household and hm.user_id=caller and hm.status='active') then
    raise exception 'already_a_member';
  end if;
  capacity:=case plan when 'casal' then 2 when 'familia' then 4 else 1 end;
  select coalesce(sum(e.quantity),0)::integer into extra_seats from public.entitlements e
    join public.store_transactions st on st.id=e.source_transaction_id and st.status='verified'
    join public.store_products sp on sp.id=st.product_id and sp.product_kind='seat_addon'
    where e.household_id=target_household and e.entitlement_code='shared_household'
      and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now());
  select count(*) into active_count from public.household_members hm
    where hm.household_id=target_household and hm.status='active';
  token_value:=replace(gen_random_uuid()::text,'-','')||replace(gen_random_uuid()::text,'-','');
  if plan='individual' or active_count>=capacity+extra_seats then
    insert into public.household_invites(household_id,invite_type,token_hash,invited_by,status,expires_at,accepted_by,accepted_at)
    values(target_household,'link',encode(sha256(convert_to(token_value,'UTF8')),'hex'),owner_id,'registered',now()+interval '7 days',caller,now());
    return query select 'registered'::text; return;
  end if;
  insert into public.household_members(household_id,user_id,role,status,joined_at)
    values(target_household,caller,'member','active',now())
    on conflict(household_id,user_id) do update set role='member',status='active',joined_at=now();
  insert into public.household_invites(household_id,invite_type,token_hash,invited_by,status,expires_at,accepted_by,accepted_at)
    values(target_household,'link',encode(sha256(convert_to(token_value,'UTF8')),'hex'),owner_id,'accepted',now()+interval '7 days',caller,now());
  return query select 'joined'::text;
end;
$$;

create or replace function public.remove_household_member(target_household uuid,target_user uuid)
returns void language plpgsql security definer set search_path=''
as $$
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if not private.is_household_admin(target_household) then raise exception 'admin_required'; end if;
  if target_user=auth.uid() then raise exception 'cannot_remove_self'; end if;
  if exists(select 1 from public.households h where h.id=target_household and h.owner_user_id=target_user) then
    raise exception 'cannot_remove_household_owner';
  end if;
  insert into public.household_member_blocks(household_id,user_id,blocked_by)
    values(target_household,target_user,auth.uid())
    on conflict(household_id,user_id) do update set blocked_by=excluded.blocked_by,blocked_at=now();
  update public.household_members set status='removed'
    where household_id=target_household and user_id=target_user and status='active';
  if not found then raise exception 'active_member_not_found'; end if;
end;
$$;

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

revoke all on function public.get_my_household_invite_code() from public,anon;
revoke all on function public.join_household_by_invite_code(text) from public,anon;
revoke all on function public.remove_household_member(uuid,uuid) from public,anon;
revoke all on function public.accept_household_invite(text) from public,anon;
grant execute on function public.get_my_household_invite_code() to authenticated;
grant execute on function public.join_household_by_invite_code(text) to authenticated;
grant execute on function public.remove_household_member(uuid,uuid) to authenticated;
grant execute on function public.accept_household_invite(text) to authenticated;
