-- Prepare Nossa Casa commerce catalog for Google Play recurring subscriptions.
-- Additive migration: preserves existing products, transactions and entitlements.
begin;

alter table public.store_products
  add column if not exists google_product_id text,
  add column if not exists base_plan_id text,
  add column if not exists billing_period text,
  add column if not exists recurring boolean not null default false;

alter table public.store_products
  drop constraint if exists store_products_purchase_type_check;
alter table public.store_products
  add constraint store_products_purchase_type_check
  check (purchase_type in ('non_consumable','consumable','subscription'));

alter table public.store_products
  add constraint store_products_billing_period_check
  check (billing_period is null or billing_period in ('monthly','yearly','one_time'));

alter table public.store_products
  add constraint store_products_recurring_consistency_check
  check (
    (recurring = false)
    or (purchase_type = 'subscription' and billing_period in ('monthly','yearly'))
  );

create unique index if not exists store_products_google_offer_unique
  on public.store_products(store, google_product_id, base_plan_id)
  where google_product_id is not null;

alter table public.store_transactions
  add column if not exists subscription_status text,
  add column if not exists expires_at timestamptz,
  add column if not exists auto_renewing boolean,
  add column if not exists linked_purchase_token text,
  add column if not exists latest_order_id text,
  add column if not exists acknowledgement_state text,
  add column if not exists last_verified_at timestamptz;

alter table public.store_transactions
  add constraint store_transactions_subscription_status_check
  check (subscription_status is null or subscription_status in
    ('pending','active','grace_period','on_hold','paused','canceled','expired','revoked','unknown'));

alter table public.entitlements
  drop constraint if exists entitlements_entitlement_code_check;
alter table public.entitlements
  add constraint entitlements_entitlement_code_check
  check (entitlement_code in ('shared_household','premium_features','ad_free','finance_insights'));

-- Old lifetime plan SKUs must not be offered to new customers.
-- Historical transactions, if any, remain intact.
update public.store_products
set active = false
where store = 'google_play'
  and id in ('nossa_casa_casal_lifetime','nossa_casa_familia_lifetime','nossa_casa_seat_addon_lifetime');

-- New recurring catalog entries remain inactive until products/base plans exist in Play Console
-- and server-side purchase verification is deployed.
insert into public.store_products
  (id, plan_code, store, purchase_type, seats_included, active, product_kind,
   amount_minor, currency, google_product_id, base_plan_id, billing_period, recurring)
values
  ('nc_casal_monthly','casal','google_play','subscription',2,false,'plan',990,'BRL','nossacasa_casal','mensal','monthly',true),
  ('nc_casal_yearly','casal','google_play','subscription',2,false,'plan',9900,'BRL','nossacasa_casal','anual','yearly',true),
  ('nc_familia_monthly','familia','google_play','subscription',4,false,'plan',1799,'BRL','nossacasa_familia','mensal','monthly',true),
  ('nc_familia_yearly','familia','google_play','subscription',4,false,'plan',17990,'BRL','nossacasa_familia','anual','yearly',true),
  ('nc_extra_member_monthly',null,'google_play','subscription',1,false,'seat_addon',499,'BRL','nossacasa_integrante_adicional','mensal','monthly',true)
on conflict (id) do update set
  plan_code = excluded.plan_code,
  purchase_type = excluded.purchase_type,
  seats_included = excluded.seats_included,
  active = false,
  product_kind = excluded.product_kind,
  amount_minor = excluded.amount_minor,
  currency = excluded.currency,
  google_product_id = excluded.google_product_id,
  base_plan_id = excluded.base_plan_id,
  billing_period = excluded.billing_period,
  recurring = excluded.recurring;

commit;