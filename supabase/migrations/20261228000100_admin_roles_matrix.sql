-- Administrative role matrix and server-side role lookup.
alter table private.platform_admins
  drop constraint if exists platform_admins_role_check;
alter table private.platform_admins
  add constraint platform_admins_role_check
  check (role in ('owner','admin','finance','support','viewer'));

create or replace function public.get_platform_admin_role(p_user_id uuid)
returns text
language sql
stable
security definer
set search_path = ''
as $$
  select pa.role
  from private.platform_admins pa
  where pa.user_id = p_user_id and pa.active = true
  limit 1;
$$;
revoke all on function public.get_platform_admin_role(uuid) from public, anon, authenticated;
grant execute on function public.get_platform_admin_role(uuid) to service_role;

comment on function public.get_platform_admin_role(uuid) is
  'Returns the active product-admin role. Must only be called after JWT validation by a trusted server function.';
