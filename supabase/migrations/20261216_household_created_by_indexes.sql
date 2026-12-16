-- Indexes for creator lookups on household-owned records.
-- Applied to Supabase project fdzxdkhzcyeigqqunnji on 2026-12-16.
create index if not exists household_tasks_created_by_idx
  on public.household_tasks (created_by);

create index if not exists shopping_items_created_by_idx
  on public.shopping_items (created_by);

create index if not exists household_events_created_by_idx
  on public.household_events (created_by);
