create or replace function public.record_platform_admin_access(p_user_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if p_user_id is null or not exists (
    select 1 from private.platform_admins
    where user_id = p_user_id and active = true
  ) then
    raise exception 'admin_access_required' using errcode = '42501';
  end if;

  update private.platform_admins
  set last_access_at = now(), updated_at = now()
  where user_id = p_user_id and active = true;

  insert into private.platform_admin_audit_log(actor_user_id, action, resource_type, metadata)
  values (p_user_id, 'admin.dashboard.viewed', 'dashboard', '{"source":"admin-overview"}'::jsonb);
end;
$$;
revoke all on function public.record_platform_admin_access(uuid) from public, anon, authenticated;
grant execute on function public.record_platform_admin_access(uuid) to service_role;
comment on function public.record_platform_admin_access(uuid) is
  'Records an authenticated administrator dashboard access. EXECUTE is restricted to service_role.';