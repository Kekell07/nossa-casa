drop policy if exists "members create household expense installments" on public.household_expense_installments;
drop policy if exists "members update household expense installments" on public.household_expense_installments;

create policy "members create household expense installments"
  on public.household_expense_installments for insert to authenticated
  with check (
    private.is_household_member(household_id)
    and exists (
      select 1 from public.household_expenses e
      where e.id = household_expense_installments.expense_id
        and e.household_id = household_expense_installments.household_id
    )
  );

create policy "members update household expense installments"
  on public.household_expense_installments for update to authenticated
  using (private.is_household_member(household_id))
  with check (
    private.is_household_member(household_id)
    and exists (
      select 1 from public.household_expenses e
      where e.id = household_expense_installments.expense_id
        and e.household_id = household_expense_installments.household_id
    )
  );