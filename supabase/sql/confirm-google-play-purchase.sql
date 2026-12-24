create or replace function public.confirm_google_play_purchase(
  p_user_id uuid,
  p_household_id uuid,
  p_product_id text,
  p_purchase_token text,
  p_order_id text,
  p_quantity integer default 1
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_house public.households%rowtype;
  v_product public.store_products%rowtype;
  v_transaction_id uuid;
  v_existing public.store_transactions%rowtype;
begin
  if p_user_id is null or p_household_id is null
     or nullif(trim(p_product_id), '') is null
     or nullif(trim(p_purchase_token), '') is null
     or p_quantity is distinct from 1 then
    raise exception 'invalid_purchase_request';
  end if;

  select * into v_existing
  from public.store_transactions
  where store = 'google_play' and purchase_token = p_purchase_token;

  if found then
    if v_existing.user_id = p_user_id
       and v_existing.household_id = p_household_id
       and v_existing.product_id = p_product_id
       and v_existing.status = 'verified' then
      return jsonb_build_object(
        'status', 'already_verified',
        'transaction_id', v_existing.id
      );
    end if;
    raise exception 'purchase_token_already_used';
  end if;

  select * into v_house
  from public.households
  where id = p_household_id
  for update;

  if not found then raise exception 'household_not_found'; end if;

  if not (
    v_house.owner_user_id = p_user_id
    or exists (
      select 1
      from public.household_members hm
      where hm.household_id = p_household_id
        and hm.user_id = p_user_id
        and hm.role = 'admin'
        and hm.status = 'active'
    )
  ) then
    raise exception 'household_admin_required';
  end if;

  select * into v_product
  from public.store_products
  where id = p_product_id
    and store = 'google_play'
    and active = true;

  if not found then raise exception 'product_unavailable'; end if;

  if v_product.product_kind = 'plan' then
    if v_product.plan_code not in ('casal', 'familia')
       or v_product.purchase_type <> 'non_consumable' then
      raise exception 'invalid_plan_product';
    end if;
    if v_house.plan_code = v_product.plan_code then
      raise exception 'plan_already_active';
    end if;
    if v_house.plan_code = 'familia' and v_product.plan_code = 'casal' then
      raise exception 'plan_downgrade_not_allowed';
    end if;
  elsif v_product.product_kind = 'seat_addon' then
    if v_house.plan_code not in ('casal', 'familia') then
      raise exception 'shared_plan_required';
    end if;
    if v_product.purchase_type <> 'consumable' then
      raise exception 'invalid_seat_product_type';
    end if;
  elsif v_product.product_kind = 'feature_addon' then
    if v_product.id <> 'nossa_casa_finance_insights'
       or v_house.plan_code <> 'individual'
       or v_product.purchase_type <> 'non_consumable' then
      raise exception 'invalid_feature_product';
    end if;
    if exists (
      select 1 from public.entitlements e
      where e.household_id = p_household_id
        and e.entitlement_code = 'finance_insights'
        and e.active = true
        and e.revoked_at is null
        and (e.ends_at is null or e.ends_at > now())
    ) then
      raise exception 'feature_already_active';
    end if;
  else
    raise exception 'unsupported_product_kind';
  end if;

  insert into public.store_transactions(
    store, product_id, user_id, household_id,
    store_transaction_id, purchase_token, order_id,
    status, verified_at, updated_at
  )
  values (
    'google_play', p_product_id, p_user_id, p_household_id,
    coalesce(nullif(trim(p_order_id), ''), p_purchase_token),
    p_purchase_token,
    nullif(trim(p_order_id), ''),
    'verified', now(), now()
  )
  on conflict (store, purchase_token) do nothing
  returning id into v_transaction_id;

  if v_transaction_id is null then
    select * into v_existing
    from public.store_transactions
    where store = 'google_play' and purchase_token = p_purchase_token;
    if v_existing.user_id = p_user_id
       and v_existing.household_id = p_household_id
       and v_existing.product_id = p_product_id
       and v_existing.status = 'verified' then
      return jsonb_build_object(
        'status', 'already_verified',
        'transaction_id', v_existing.id
      );
    end if;
    raise exception 'purchase_token_already_used';
  end if;

  if v_product.product_kind = 'plan' then
    update public.households
    set plan_code = v_product.plan_code, updated_at = now()
    where id = p_household_id;

    insert into public.entitlements(
      household_id, entitlement_code, quantity, source_transaction_id, active
    )
    values
      (p_household_id, 'shared_household', v_product.seats_included, v_transaction_id, true),
      (p_household_id, 'premium_features', 1, v_transaction_id, true),
      (p_household_id, 'ad_free', 1, v_transaction_id, true),
      (p_household_id, 'finance_insights', 1, v_transaction_id, true)
    on conflict (household_id, entitlement_code, source_transaction_id) do nothing;
  elsif v_product.product_kind = 'seat_addon' then
    insert into public.entitlements(
      household_id, entitlement_code, quantity, source_transaction_id, active
    )
    values (
      p_household_id, 'shared_household', v_product.seats_included, v_transaction_id, true
    )
    on conflict (household_id, entitlement_code, source_transaction_id) do nothing;
  else
    insert into public.entitlements(
      household_id, entitlement_code, quantity, source_transaction_id, active
    )
    values (
      p_household_id, 'finance_insights', 1, v_transaction_id, true
    )
    on conflict (household_id, entitlement_code, source_transaction_id) do nothing;
  end if;

  return jsonb_build_object(
    'status', 'verified',
    'transaction_id', v_transaction_id,
    'product_kind', v_product.product_kind
  );
end;
$function$;

revoke all on function public.confirm_google_play_purchase(uuid, uuid, text, text, text, integer) from public, anon, authenticated;
grant execute on function public.confirm_google_play_purchase(uuid, uuid, text, text, text, integer) to service_role;