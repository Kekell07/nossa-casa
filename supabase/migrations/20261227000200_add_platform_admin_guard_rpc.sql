create or replace function public.is_platform_admin(p_user_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from private.platform_admins pa
    where pa.user_id = p_user_id
      and pa.active = true
  );
$$;
revoke all on function public.is_platform_admin(uuid) from public, anon, authenticated;
grant execute on function public.is_platform_admin(uuid) to service_role;
comment on function public.is_platform_admin(uuid) is
  'Internal authorization helper. EXECUTE is restricted to service_role; callers must validate the Supabase user JWT before invoking it.';