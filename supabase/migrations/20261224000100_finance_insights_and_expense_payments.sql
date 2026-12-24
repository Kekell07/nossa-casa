-- Finance insights purchase and actual expense payment attribution.
alter table public.store_products drop constraint if exists store_products_product_kind_check;
alter table public.store_products add constraint store_products_product_kind_check
  check (product_kind in ('plan','seat_addon','feature_addon'));
alter table public.store_products drop constraint if exists store_products_plan_code_check;
alter table public.store_products add constraint store_products_plan_code_check
  check (
    (product_kind = 'plan' and plan_code in ('casal','familia'))
    or (product_kind in ('seat_addon','feature_addon') and plan_code is null)
  );
create unique index if not exists household_expenses_id_household_unique
  on public.household_expenses(id, household_id);
create table if not exists public.household_expense_payments (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  expense_id uuid not null,
  user_id uuid not null references auth.users(id) on delete restrict,
  amount_minor bigint not null check (amount_minor > 0),
  paid_at timestamptz not null default now(),
  recorded_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now(),
  constraint household_expense_payments_expense_fk
    foreign key (expense_id, household_id)
    references public.household_expenses(id, household_id) on delete cascade
);
create index if not exists idx_expense_payments_household_paid_at
  on public.household_expense_payments(household_id, paid_at desc);
create index if not exists idx_expense_payments_expense
  on public.household_expense_payments(expense_id);
alter table public.household_expense_payments enable row level security;
grant select, insert on public.household_expense_payments to authenticated;
grant all on public.household_expense_payments to service_role;
drop policy if exists "household members read expense payments" on public.household_expense_payments;
create policy "household members read expense payments"
on public.household_expense_payments for select to authenticated
using (private.is_household_member(household_id));
drop policy if exists "members record own expense payments" on public.household_expense_payments;
create policy "members record own expense payments"
on public.household_expense_payments for insert to authenticated
with check (
  user_id = (select auth.uid())
  and recorded_by = (select auth.uid())
  and private.is_household_member(household_id)
);
create or replace function public.refresh_household_expense_paid_status()
returns trigger language plpgsql security definer set search_path = ''
as $$
declare v_expense_id uuid;
begin
  v_expense_id := coalesce(new.expense_id, old.expense_id);
  update public.household_expenses e
  set is_paid = coalesce((
        select sum(p.amount_minor) >= e.amount_minor
        from public.household_expense_payments p where p.expense_id = e.id
      ), false),
      paid_at = (select max(p.paid_at) from public.household_expense_payments p where p.expense_id = e.id),
      updated_at = now()
  where e.id = v_expense_id;
  return coalesce(new, old);
end;
$$;
revoke all on function public.refresh_household_expense_paid_status() from public, anon, authenticated;
drop trigger if exists trg_refresh_expense_paid_status on public.household_expense_payments;
create trigger trg_refresh_expense_paid_status
after insert or update or delete on public.household_expense_payments
for each row execute function public.refresh_household_expense_paid_status();
insert into public.store_products(id, plan_code, store, purchase_type, seats_included, active, product_kind, amount_minor, currency)
values ('nossa_casa_finance_insights', null, 'google_play', 'non_consumable', 1, true, 'feature_addon', 990, 'BRL')
on conflict (id) do update set store = excluded.store, purchase_type = excluded.purchase_type,
  active = excluded.active, product_kind = excluded.product_kind,
  amount_minor = excluded.amount_minor, currency = excluded.currency;
