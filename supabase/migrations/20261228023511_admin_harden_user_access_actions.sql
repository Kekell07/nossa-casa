create or replace function public.admin_assert_user_access_target(p_target uuid)
returns boolean
language plpgsql
security definer
set search_path = ''
as $function$
begin
  if p_target is null then
    raise exception 'invalid_user_id' using errcode = '22023';
  end if;
  if exists (select 1 from private.platform_admins where user_id = p_target) then
    raise exception 'administrator_account_protected' using errcode = '42501';
  end if;
  return true;
end;
$function$;

revoke all on function public.admin_assert_user_access_target(uuid) from public;
revoke all on function public.admin_assert_user_access_target(uuid) from anon, authenticated;
grant execute on function public.admin_assert_user_access_target(uuid) to service_role;

create or replace function public.admin_record_user_access_change(
  p_actor uuid,
  p_target uuid,
  p_action text,
  p_ban_until timestamptz default null
)
returns void
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_actor_role text;
begin
  if p_actor is null or p_target is null or p_actor = p_target then
    raise exception 'invalid_user_access_change' using errcode = '22023';
  end if;

  select role into v_actor_role
  from private.platform_admins
  where user_id = p_actor and active = true;

  if coalesce(v_actor_role, '') not in ('owner', 'admin', 'support') then
    raise exception 'admin_permission_denied' using errcode = '42501';
  end if;

  if exists (select 1 from private.platform_admins where user_id = p_target) then
    raise exception 'cannot_change_administrator_account' using errcode = '42501';
  end if;

  if p_action not in ('user.suspended', 'user.reactivated') then
    raise exception 'invalid_user_access_action' using errcode = '22023';
  end if;

  insert into private.platform_admin_audit_log(
    actor_user_id, action, resource_type, resource_id, metadata
  )
  values (p_actor, p_action, 'auth_user', p_target::text, jsonb_build_object('ban_until', p_ban_until));
end;
$function$;

revoke all on function public.admin_record_user_access_change(uuid, uuid, text, timestamptz) from public;
revoke all on function public.admin_record_user_access_change(uuid, uuid, text, timestamptz) from anon, authenticated;
grant execute on function public.admin_record_user_access_change(uuid, uuid, text, timestamptz) to service_role;
