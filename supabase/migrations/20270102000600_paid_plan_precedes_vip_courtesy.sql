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
    (select sp.plan_code from public.entitlements e
      join public.store_transactions st on st.id=e.source_transaction_id and st.status='verified'
      join public.store_products sp on sp.id=st.product_id and sp.product_kind='plan'
      where e.household_id=target_household and e.entitlement_code='premium_features'
        and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now())
      order by e.created_at desc limit 1),
    (select c.plan_code from public.admin_plan_courtesies c
      where c.household_id=target_household and c.revoked_at is null and c.ends_at>now()
      order by c.created_at desc limit 1),
    h.plan_code
  ) into v_plan from public.households h where h.id=target_household;
  return query select v_plan;
end;
$function$;

create or replace function public.get_household_capacity(target_household uuid)
returns table(plan_code text,base_seats integer,extra_seats integer,occupied_seats integer,available_seats integer)
language plpgsql security definer set search_path to ''
as $function$
declare current_plan text; base_count integer; extra_count integer; occupied_count integer;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if not private.is_household_admin(target_household) then raise exception 'admin_required'; end if;
  select coalesce(
    (select sp.plan_code from public.entitlements e
      join public.store_transactions st on st.id=e.source_transaction_id and st.status='verified'
      join public.store_products sp on sp.id=st.product_id and sp.product_kind='plan'
      where e.household_id=target_household and e.entitlement_code='premium_features'
        and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now())
      order by e.created_at desc limit 1),
    (select c.plan_code from public.admin_plan_courtesies c
      where c.household_id=target_household and c.revoked_at is null and c.ends_at>now()
      order by c.created_at desc limit 1),
    h.plan_code
  ) into current_plan from public.households h where h.id=target_household;
  if current_plan is null then raise exception 'household_not_found'; end if;
  base_count:=case current_plan when 'casal' then 2 when 'familia' then 4 else 1 end;
  select coalesce(sum(e.quantity),0)::integer into extra_count
  from public.entitlements e join public.store_transactions st on st.id=e.source_transaction_id and st.status='verified'
  join public.store_products sp on sp.id=st.product_id and sp.product_kind='seat_addon'
  where e.household_id=target_household and e.entitlement_code='shared_household'
    and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now());
  select (select count(*) from public.household_members hm where hm.household_id=target_household and hm.status='active')
    + (select count(*) from public.household_invites hi where hi.household_id=target_household and hi.status='pending' and hi.expires_at>now())
  into occupied_count;
  return query select current_plan,base_count,extra_count,occupied_count,greatest(base_count+extra_count-occupied_count,0);
end;
$function$;
