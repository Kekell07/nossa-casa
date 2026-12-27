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

create or replace function public.admin_list_platform_admins()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce(
    jsonb_agg(jsonb_build_object(
      'user_id', pa.user_id,
      'role', pa.role,
      'active', pa.active,
      'created_at', pa.created_at,
      'last_access_at', pa.last_access_at
    ) order by pa.created_at),
    '[]'::jsonb
  )
  from private.platform_admins pa;
$$;

create or replace function public.admin_upsert_platform_admin(
  p_user_id uuid, p_role text, p_active boolean, p_actor uuid
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare v_row private.platform_admins;
begin
  if p_actor is null or public.get_platform_admin_role(p_actor) is distinct from 'owner'
     or p_user_id is null or p_user_id = p_actor
     or p_role is null or p_role not in ('admin','finance','support','viewer')
     or p_active is null
  then raise exception 'owner_required_or_invalid_data' using errcode = '42501'; end if;

  if exists (
    select 1 from private.platform_admins
    where user_id = p_user_id and role = 'owner'
  ) then
    raise exception 'owner_protected' using errcode = '42501';
  end if;

  insert into private.platform_admins(user_id,role,active,created_by,updated_at)
  values (p_user_id,p_role,p_active,p_actor,now())
  on conflict (user_id) do update
    set role = excluded.role, active = excluded.active, updated_at = now()
  returning * into v_row;

  insert into private.platform_admin_audit_log(actor_user_id,action,resource_type,resource_id,metadata)
  values (p_actor,'admin.role.updated','platform_admin',p_user_id::text,
    jsonb_build_object('role',p_role,'active',p_active));

  return jsonb_build_object('user_id',v_row.user_id,'role',v_row.role,'active',v_row.active);
end;
$$;

revoke all on function public.admin_list_platform_admins() from public, anon, authenticated;
revoke all on function public.admin_upsert_platform_admin(uuid,text,boolean,uuid) from public, anon, authenticated;
grant execute on function public.admin_list_platform_admins() to service_role;
grant execute on function public.admin_upsert_platform_admin(uuid,text,boolean,uuid) to service_role;
