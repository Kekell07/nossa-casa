-- Validate allocations server-side and replace them atomically.
create or replace function public.replace_household_expense_allocations(
  p_expense_id uuid,
  p_allocations jsonb
) returns void
language plpgsql
security invoker
set search_path = ''
as $$
declare
  target_household uuid;
  expense_total bigint;
  allocations_total bigint := 0;
  item jsonb;
  target_user uuid;
  target_amount bigint;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if p_allocations is null or jsonb_typeof(p_allocations) <> 'array' then
    raise exception 'allocations_must_be_array';
  end if;
  select e.household_id, e.amount_minor into target_household, expense_total
  from public.household_expenses e where e.id = p_expense_id;
  if target_household is null or not private.is_household_member(target_household) then
    raise exception 'expense_not_accessible';
  end if;
  for item in select value from jsonb_array_elements(p_allocations)
  loop
    if jsonb_typeof(item) <> 'object' or coalesce(item->>'user_id','') = ''
       or coalesce(item->>'amount_minor','') !~ '^[0-9]+$' then raise exception 'invalid_allocation'; end if;
    target_user := (item->>'user_id')::uuid;
    target_amount := (item->>'amount_minor')::bigint;
    if target_amount < 0 then raise exception 'negative_allocation'; end if;
    if not exists (select 1 from public.household_members hm where hm.household_id = target_household and hm.user_id = target_user and hm.status = 'active') then
      raise exception 'allocation_user_not_active_member';
    end if;
    allocations_total := allocations_total + target_amount;
  end loop;
  if allocations_total <> expense_total then raise exception 'allocation_total_must_equal_expense_total'; end if;
  delete from public.household_expense_allocations where household_id = target_household and expense_id = p_expense_id;
  insert into public.household_expense_allocations (household_id, expense_id, user_id, amount_minor, created_by)
  select target_household, p_expense_id, (item->>'user_id')::uuid, (item->>'amount_minor')::bigint, auth.uid()
  from jsonb_array_elements(p_allocations) as rows(item)
  where (item->>'amount_minor')::bigint > 0;
end;
$$;
grant execute on function public.replace_household_expense_allocations(uuid, jsonb) to authenticated;
