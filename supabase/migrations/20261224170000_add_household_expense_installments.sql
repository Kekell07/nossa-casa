alter table public.household_expenses
  add column if not exists installment_count integer,
  add column if not exists first_due_date date;

alter table public.household_expenses
  drop constraint if exists household_expenses_installment_count_check;
alter table public.household_expenses
  add constraint household_expenses_installment_count_check
  check (installment_count is null or installment_count between 1 and 180);

create table if not exists public.household_expense_installments (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  expense_id uuid not null references public.household_expenses(id) on delete cascade,
  installment_number integer not null check (installment_number between 1 and 180),
  amount_minor bigint not null check (amount_minor > 0),
  due_date date not null,
  paid_at timestamptz,
  paid_by uuid references auth.users(id) on delete set null,
  created_at timestamptz not null default now(),
  unique (expense_id, installment_number)
);

create index if not exists household_expense_installments_household_due_idx
  on public.household_expense_installments(household_id, due_date, paid_at);
create index if not exists household_expense_installments_expense_idx
  on public.household_expense_installments(expense_id, installment_number);

alter table public.household_expense_installments enable row level security;
grant select, insert, update, delete on public.household_expense_installments to authenticated;

create policy "members read household expense installments"
  on public.household_expense_installments for select to authenticated
  using (private.is_household_member(household_id));

create policy "members create household expense installments"
  on public.household_expense_installments for insert to authenticated
  with check (
    private.is_household_member(household_id)
    and exists (
      select 1 from public.household_expenses e
      where e.id = expense_id and e.household_id = household_id
    )
  );

create policy "members update household expense installments"
  on public.household_expense_installments for update to authenticated
  using (private.is_household_member(household_id))
  with check (
    private.is_household_member(household_id)
    and exists (
      select 1 from public.household_expenses e
      where e.id = expense_id and e.household_id = household_id
    )
  );

create policy "members delete household expense installments"
  on public.household_expense_installments for delete to authenticated
  using (private.is_household_member(household_id));

create or replace function private.track_household_expense_installment_payment()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if new.paid_at is null then
    new.paid_by := null;
  elsif tg_op = 'INSERT' or new.paid_at is distinct from old.paid_at or new.paid_by is distinct from old.paid_by then
    new.paid_by := (select auth.uid());
  end if;
  return new;
end;
$$;

drop trigger if exists track_household_expense_installment_payment
  on public.household_expense_installments;
create trigger track_household_expense_installment_payment
  before insert or update of paid_at, paid_by
  on public.household_expense_installments
  for each row execute function private.track_household_expense_installment_payment();

revoke all on function private.track_household_expense_installment_payment() from public, anon, authenticated;