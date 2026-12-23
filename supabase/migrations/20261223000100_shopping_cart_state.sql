-- Persist shopping cart state for every member of a household.
alter table public.shopping_items
  add column if not exists is_in_cart boolean not null default false;

drop policy if exists "members update shopping items" on public.shopping_items;
create policy "members update shopping items"
on public.shopping_items
for update
to authenticated
using (private.is_household_member(household_id))
with check (private.is_household_member(household_id));
