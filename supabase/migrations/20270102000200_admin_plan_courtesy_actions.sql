create or replace function public.admin_grant_plan_courtesy(
  p_actor uuid,p_user_id uuid,p_household_id uuid,p_plan_code text,p_duration_days integer,p_reason text
) returns jsonb language plpgsql security definer set search_path to ''
as $function$
declare v_role text; v_house public.households%rowtype; v_grant public.admin_plan_courtesies%rowtype; v_end timestamptz; v_seats integer;
begin
  select public.get_platform_admin_role(p_actor) into v_role;
  if v_role not in ('owner','admin') then raise exception 'admin_required'; end if;
  if p_plan_code not in ('casal','familia') then raise exception 'invalid_plan'; end if;
  if p_duration_days is null or p_duration_days<1 or p_duration_days>3650 then raise exception 'invalid_duration'; end if;
  if length(trim(coalesce(p_reason,'')))<3 or length(trim(p_reason))>500 then raise exception 'invalid_reason'; end if;
  select * into v_house from public.households where id=p_household_id and owner_user_id=p_user_id for update;
  if not found then raise exception 'household_not_owned_by_user'; end if;
  if v_house.plan_code <> 'individual' then raise exception 'household_not_basic'; end if;
  if exists(select 1 from public.entitlements e where e.household_id=p_household_id and e.entitlement_code='premium_features'
    and e.source_transaction_id is not null and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now())) then
    raise exception 'paid_plan_already_active';
  end if;
  if exists(select 1 from public.admin_plan_courtesies c where c.household_id=p_household_id and c.revoked_at is null and c.ends_at>now()) then
    raise exception 'courtesy_already_active';
  end if;
  v_end:=now()+make_interval(days=>p_duration_days);
  v_seats:=case p_plan_code when 'familia' then 4 else 2 end;
  insert into public.admin_plan_courtesies(user_id,household_id,plan_code,previous_plan_code,reason,granted_by,starts_at,ends_at)
  values(p_user_id,p_household_id,p_plan_code,'individual',trim(p_reason),p_actor,now(),v_end) returning * into v_grant;
  insert into public.entitlements(household_id,entitlement_code,quantity,source_transaction_id,active,starts_at,ends_at,revoked_at)
  values
    (p_household_id,'shared_household',v_seats,null,true,v_grant.starts_at,v_end,null),
    (p_household_id,'premium_features',1,null,true,v_grant.starts_at,v_end,null),
    (p_household_id,'ad_free',1,null,true,v_grant.starts_at,v_end,null)
  on conflict(household_id,entitlement_code) where source_transaction_id is null
  do update set quantity=excluded.quantity,active=true,starts_at=excluded.starts_at,ends_at=excluded.ends_at,revoked_at=null;
  insert into public.admin_operations_audit(actor_user_id,actor_role,action,resource_type,resource_id,details)
  values(p_actor,v_role,'plan_courtesy.granted','household',p_household_id::text,
    jsonb_build_object('grant_id',v_grant.id,'user_id',p_user_id,'plan_code',p_plan_code,'duration_days',p_duration_days,'ends_at',v_end,'reason',trim(p_reason)));
  return jsonb_build_object('id',v_grant.id,'user_id',p_user_id,'household_id',p_household_id,'plan_code',p_plan_code,
    'starts_at',v_grant.starts_at,'ends_at',v_end,'reason',trim(p_reason),'granted_by',p_actor);
end;
$function$;

create or replace function public.admin_revoke_plan_courtesy(p_actor uuid,p_grant_id uuid,p_reason text)
returns jsonb language plpgsql security definer set search_path to ''
as $function$
declare v_role text; v_grant public.admin_plan_courtesies%rowtype;
begin
  select public.get_platform_admin_role(p_actor) into v_role;
  if v_role not in ('owner','admin') then raise exception 'admin_required'; end if;
  if length(trim(coalesce(p_reason,'')))<3 or length(trim(p_reason))>500 then raise exception 'invalid_reason'; end if;
  select * into v_grant from public.admin_plan_courtesies where id=p_grant_id for update;
  if not found then raise exception 'courtesy_not_found'; end if;
  if v_grant.revoked_at is not null then raise exception 'courtesy_already_revoked'; end if;
  update public.admin_plan_courtesies set revoked_at=now(),revoked_by=p_actor,revoke_reason=trim(p_reason) where id=p_grant_id;
  update public.entitlements set active=false,revoked_at=now()
    where household_id=v_grant.household_id and source_transaction_id is null and starts_at=v_grant.starts_at
      and entitlement_code in ('shared_household','premium_features','ad_free');
  insert into public.admin_operations_audit(actor_user_id,actor_role,action,resource_type,resource_id,details)
  values(p_actor,v_role,'plan_courtesy.revoked','household',v_grant.household_id::text,
    jsonb_build_object('grant_id',p_grant_id,'user_id',v_grant.user_id,'plan_code',v_grant.plan_code,'reason',trim(p_reason)));
  return jsonb_build_object('id',p_grant_id,'revoked_at',now(),'revoked_by',p_actor);
end;
$function$;
revoke all on function public.admin_grant_plan_courtesy(uuid,uuid,uuid,text,integer,text) from public,anon,authenticated;
revoke all on function public.admin_revoke_plan_courtesy(uuid,uuid,text) from public,anon,authenticated;
grant execute on function public.admin_grant_plan_courtesy(uuid,uuid,uuid,text,integer,text) to service_role;
grant execute on function public.admin_revoke_plan_courtesy(uuid,uuid,text) to service_role;
