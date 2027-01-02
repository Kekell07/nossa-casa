create or replace function public.get_household_effective_plan(target_household uuid)
returns table(plan_code text)
language plpgsql security definer set search_path to ''
as $function$
declare v_plan text;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if not exists (
    select 1 from public.households h
    where h.id=target_household and (
      h.owner_user_id=auth.uid() or exists (
        select 1 from public.household_members hm
        where hm.household_id=h.id and hm.user_id=auth.uid() and hm.status='active'
      )
    )
  ) then raise exception 'household_access_required'; end if;
  select coalesce(
    (select c.plan_code from public.admin_plan_courtesies c
      where c.household_id=target_household and c.revoked_at is null and c.ends_at>now()
      order by c.created_at desc limit 1),
    h.plan_code
  ) into v_plan from public.households h where h.id=target_household;
  return query select v_plan;
end;
$function$;
grant execute on function public.get_household_effective_plan(uuid) to authenticated;
