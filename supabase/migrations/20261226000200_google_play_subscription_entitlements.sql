-- Recurring Google Play subscription verification and entitlement lifecycle.
create or replace function public.apply_google_play_subscription(
  p_user_id uuid,
  p_household_id uuid,
  p_product_id text,
  p_purchase_token text,
  p_order_id text,
  p_subscription_status text,
  p_expires_at timestamptz,
  p_auto_renewing boolean,
  p_linked_purchase_token text,
  p_acknowledgement_state text
) returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_house public.households%rowtype;
  v_product public.store_products%rowtype;
  v_tx public.store_transactions%rowtype;
  v_tx_id uuid;
  v_access boolean;
begin
  if p_user_id is null or p_household_id is null or nullif(trim(p_product_id),'') is null
     or nullif(trim(p_purchase_token),'') is null or p_expires_at is null then
    raise exception 'invalid_subscription_request';
  end if;
  if p_subscription_status not in ('pending','active','grace_period','on_hold','paused','canceled','expired','revoked','unknown') then
    raise exception 'invalid_subscription_status';
  end if;

  select * into v_house from public.households where id=p_household_id for update;
  if not found then raise exception 'household_not_found'; end if;
  if not (v_house.owner_user_id=p_user_id or exists(
    select 1 from public.household_members hm
    where hm.household_id=p_household_id and hm.user_id=p_user_id
      and hm.role='admin' and hm.status='active'
  )) then raise exception 'household_admin_required'; end if;

  select * into v_product from public.store_products
  where id=p_product_id and store='google_play' and active=true
    and purchase_type='subscription' and recurring=true;
  if not found then raise exception 'product_unavailable'; end if;

  select * into v_tx from public.store_transactions
  where store='google_play' and purchase_token=p_purchase_token for update;
  if found then
    if v_tx.user_id<>p_user_id or v_tx.household_id<>p_household_id or v_tx.product_id<>p_product_id then
      raise exception 'purchase_token_already_used';
    end if;
    v_tx_id := v_tx.id;
    update public.store_transactions set
      status=case when p_subscription_status in ('active','grace_period','canceled') and p_expires_at>now()
                  then 'verified' else 'revoked' end,
      subscription_status=p_subscription_status, expires_at=p_expires_at,
      auto_renewing=coalesce(p_auto_renewing,false),
      linked_purchase_token=nullif(p_linked_purchase_token,''),
      latest_order_id=nullif(p_order_id,''), order_id=nullif(p_order_id,''),
      acknowledgement_state=p_acknowledgement_state,
      last_verified_at=now(), verified_at=coalesce(verified_at,now()), updated_at=now()
    where id=v_tx_id;
  else
    insert into public.store_transactions(
      store,product_id,user_id,household_id,store_transaction_id,original_transaction_id,
      purchase_token,order_id,status,verified_at,subscription_status,expires_at,
      auto_renewing,linked_purchase_token,latest_order_id,acknowledgement_state,last_verified_at,updated_at
    ) values (
      'google_play',p_product_id,p_user_id,p_household_id,
      coalesce(nullif(p_order_id,''),p_purchase_token),
      nullif(p_linked_purchase_token,''),p_purchase_token,nullif(p_order_id,''),
      case when p_subscription_status in ('active','grace_period','canceled') and p_expires_at>now()
           then 'verified' else 'revoked' end,
      now(),p_subscription_status,p_expires_at,coalesce(p_auto_renewing,false),
      nullif(p_linked_purchase_token,''),nullif(p_order_id,''),p_acknowledgement_state,now(),now()
    ) returning id into v_tx_id;
  end if;

  v_access := p_subscription_status in ('active','grace_period','canceled') and p_expires_at>now();

  if v_access then
    if v_product.product_kind='plan' then
      update public.households set plan_code=v_product.plan_code,updated_at=now() where id=p_household_id;
      insert into public.entitlements(household_id,entitlement_code,quantity,source_transaction_id,active,starts_at,ends_at,revoked_at)
      values
        (p_household_id,'shared_household',v_product.seats_included,v_tx_id,true,now(),p_expires_at,null),
        (p_household_id,'premium_features',1,v_tx_id,true,now(),p_expires_at,null),
        (p_household_id,'ad_free',1,v_tx_id,true,now(),p_expires_at,null)
      on conflict(household_id,entitlement_code,source_transaction_id) do update
        set quantity=excluded.quantity,active=true,starts_at=excluded.starts_at,ends_at=excluded.ends_at,revoked_at=null;
    elsif v_product.product_kind='seat_addon' then
      if v_house.plan_code not in ('casal','familia') then raise exception 'shared_plan_required'; end if;
      insert into public.entitlements(household_id,entitlement_code,quantity,source_transaction_id,active,starts_at,ends_at,revoked_at)
      values(p_household_id,'shared_household',v_product.seats_included,v_tx_id,true,now(),p_expires_at,null)
      on conflict(household_id,entitlement_code,source_transaction_id) do update
        set quantity=excluded.quantity,active=true,ends_at=excluded.ends_at,revoked_at=null;
    else
      raise exception 'unsupported_subscription_product';
    end if;
  else
    update public.entitlements set active=false,revoked_at=coalesce(revoked_at,now()),ends_at=least(coalesce(ends_at,p_expires_at),p_expires_at)
    where source_transaction_id=v_tx_id;
    if v_product.product_kind='plan' and not exists(
      select 1 from public.entitlements e join public.store_transactions st on st.id=e.source_transaction_id
      join public.store_products sp on sp.id=st.product_id
      where e.household_id=p_household_id and e.entitlement_code='shared_household'
        and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now())
        and sp.product_kind='plan' and st.id<>v_tx_id
    ) then
      update public.households set plan_code='individual',updated_at=now() where id=p_household_id;
    end if;
  end if;

  return jsonb_build_object('status',case when v_access then 'active' else 'inactive' end,
    'transaction_id',v_tx_id,'subscription_status',p_subscription_status,'expires_at',p_expires_at);
end;
$$;

revoke all on function public.apply_google_play_subscription(uuid,uuid,text,text,text,text,timestamptz,boolean,text,text) from public,anon,authenticated;
grant execute on function public.apply_google_play_subscription(uuid,uuid,text,text,text,text,timestamptz,boolean,text,text) to service_role;
