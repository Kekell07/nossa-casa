create or replace function public.remove_household_member(target_household uuid, target_user uuid)
returns void
language plpgsql
security definer
set search_path to ''
as $function$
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
$function$;

create or replace function public.block_household_member(target_household uuid, target_user uuid)
returns void
language plpgsql
security definer
set search_path to ''
as $function$
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if not private.is_household_admin(target_household) then raise exception 'admin_required'; end if;
  if target_user = auth.uid() then raise exception 'cannot_remove_self'; end if;
  if exists(select 1 from public.households h where h.id=target_household and h.owner_user_id=target_user) then
    raise exception 'cannot_remove_household_owner';
  end if;
  insert into public.household_member_blocks(household_id,user_id,blocked_by)
  values(target_household,target_user,auth.uid())
  on conflict(household_id,user_id) do update
    set blocked_by=excluded.blocked_by, blocked_at=now();
  update public.household_members hm
  set status='removed'
  where hm.household_id=target_household and hm.user_id=target_user and hm.status='active';
  if not found then raise exception 'active_member_not_found'; end if;
end;
$function$;

revoke all on function public.remove_household_member(uuid,uuid) from public;
revoke all on function public.remove_household_member(uuid,uuid) from anon;
grant execute on function public.remove_household_member(uuid,uuid) to authenticated;

revoke all on function public.block_household_member(uuid,uuid) from public;
revoke all on function public.block_household_member(uuid,uuid) from anon;
grant execute on function public.block_household_member(uuid,uuid) to authenticated;
