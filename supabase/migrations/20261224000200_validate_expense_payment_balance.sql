create or replace function public.validate_household_expense_payment_amount()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_expense_amount bigint;
  v_already_paid bigint;
begin
  select e.amount_minor into v_expense_amount
  from public.household_expenses e
  where e.id = new.expense_id and e.household_id = new.household_id
  for update;
  if not found then raise exception 'expense_not_found'; end if;

  select coalesce(sum(p.amount_minor), 0) into v_already_paid
  from public.household_expense_payments p
  where p.expense_id = new.expense_id;

  if new.amount_minor <= 0 or v_already_paid + new.amount_minor > v_expense_amount then
    raise exception 'payment_exceeds_expense_balance';
  end if;
  return new;
end;
$$;
revoke all on function public.validate_household_expense_payment_amount() from public, anon, authenticated;
drop trigger if exists trg_validate_expense_payment_amount on public.household_expense_payments;
create trigger trg_validate_expense_payment_amount
before insert on public.household_expense_payments
for each row execute function public.validate_household_expense_payment_amount();
