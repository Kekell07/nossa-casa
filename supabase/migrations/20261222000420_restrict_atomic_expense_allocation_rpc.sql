-- Restrict the atomic allocation RPC to authenticated household members.
revoke all on function public.replace_household_expense_allocations(uuid, jsonb) from public, anon;
grant execute on function public.replace_household_expense_allocations(uuid, jsonb) to authenticated;
