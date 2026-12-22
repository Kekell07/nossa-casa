-- Keep SELECT under its dedicated read policy and avoid duplicate permissive SELECT policies.
drop policy if exists "members manage household finance settings" on public.household_finance_settings;
create policy "members create household finance settings"
  on public.household_finance_settings for insert to authenticated
  with check (
    private.is_household_member(household_id)
    and updated_by = (select auth.uid())
    and (division_model_key = 'assigned_bills' or exists (
      select 1 from public.households h where h.id = household_finance_settings.household_id and h.plan_code in ('casal','familia')
    ))
  );
create policy "members update household finance settings"
  on public.household_finance_settings for update to authenticated
  using (private.is_household_member(household_id))
  with check (
    private.is_household_member(household_id)
    and updated_by = (select auth.uid())
    and (division_model_key = 'assigned_bills' or exists (
      select 1 from public.households h where h.id = household_finance_settings.household_id and h.plan_code in ('casal','familia')
    ))
  );
create policy "members delete household finance settings"
  on public.household_finance_settings for delete to authenticated
  using (private.is_household_member(household_id));
