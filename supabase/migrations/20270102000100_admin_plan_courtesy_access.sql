alter table public.entitlements alter column source_transaction_id drop not null;

create table if not exists public.admin_plan_courtesies (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  household_id uuid not null references public.households(id) on delete cascade,
  plan_code text not null check (plan_code in ('casal','familia')),
  previous_plan_code text not null,
  reason text not null check (char_length(trim(reason)) between 3 and 500),
  granted_by uuid not null references auth.users(id),
  starts_at timestamptz not null default now(),
  ends_at timestamptz not null,
  revoked_at timestamptz,
  revoked_by uuid references auth.users(id),
  revoke_reason text,
  created_at timestamptz not null default now(),
  constraint admin_plan_courtesies_valid_period check (ends_at > starts_at)
);
create index if not exists admin_plan_courtesies_user_created
  on public.admin_plan_courtesies(user_id, created_at desc);
alter table public.admin_plan_courtesies enable row level security;
create unique index if not exists entitlements_one_admin_grant_per_code
  on public.entitlements(household_id, entitlement_code)
  where source_transaction_id is null;

create or replace function public.get_household_capacity(target_household uuid)
returns table(plan_code text, base_seats integer, extra_seats integer, occupied_seats integer, available_seats integer)
language plpgsql security definer set search_path to ''
as $function$
declare current_plan text; base_count integer; extra_count integer; occupied_count integer;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if not private.is_household_admin(target_household) then raise exception 'admin_required'; end if;
  select coalesce(
    (select c.plan_code from public.admin_plan_courtesies c
      where c.household_id=target_household and c.revoked_at is null and c.ends_at>now()
      order by c.created_at desc limit 1), h.plan_code
  ) into current_plan from public.households h where h.id=target_household;
  if current_plan is null then raise exception 'household_not_found'; end if;
  base_count := case current_plan when 'casal' then 2 when 'familia' then 4 else 1 end;
  select coalesce(sum(e.quantity),0)::integer into extra_count
  from public.entitlements e
  join public.store_transactions st on st.id=e.source_transaction_id and st.status='verified'
  join public.store_products sp on sp.id=st.product_id and sp.product_kind='seat_addon'
  where e.household_id=target_household and e.entitlement_code='shared_household'
    and e.active and e.revoked_at is null and (e.ends_at is null or e.ends_at>now());
  select (select count(*) from public.household_members hm where hm.household_id=target_household and hm.status='active')
    + (select count(*) from public.household_invites hi where hi.household_id=target_household and hi.status='pending' and hi.expires_at>now())
  into occupied_count;
  return query select current_plan,base_count,extra_count,occupied_count,greatest(base_count+extra_count-occupied_count,0);
end;
$function$;
comment on table public.admin_plan_courtesies is 'Temporary admin-granted Casal/Familia access. Separate from store transactions and expires automatically by ends_at.';
