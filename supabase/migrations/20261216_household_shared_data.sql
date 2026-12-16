-- Shared household data for Nossa Casa.
create table if not exists public.household_tasks (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  title text not null check (length(trim(title)) between 1 and 240),
  is_done boolean not null default false,
  created_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists household_tasks_household_created_idx
  on public.household_tasks(household_id, created_at desc);

create table if not exists public.shopping_items (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  title text not null check (length(trim(title)) between 1 and 160),
  created_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now()
);
create index if not exists shopping_items_household_created_idx
  on public.shopping_items(household_id, created_at desc);

create table if not exists public.household_events (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  title text not null check (length(trim(title)) between 1 and 240),
  event_at timestamptz,
  created_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now()
);
create index if not exists household_events_household_event_idx
  on public.household_events(household_id, event_at nulls last, created_at desc);

alter table public.household_tasks enable row level security;
alter table public.shopping_items enable row level security;
alter table public.household_events enable row level security;

grant select, insert, update, delete on public.household_tasks, public.shopping_items, public.household_events to authenticated;

create policy "members read household tasks" on public.household_tasks
for select to authenticated using (private.is_household_member(household_id));
create policy "members create household tasks" on public.household_tasks
for insert to authenticated with check (
  private.is_household_member(household_id) and created_by = (select auth.uid())
);
create policy "members update household tasks" on public.household_tasks
for update to authenticated using (private.is_household_member(household_id))
with check (private.is_household_member(household_id));
create policy "members delete household tasks" on public.household_tasks
for delete to authenticated using (private.is_household_member(household_id));

create policy "members read shopping items" on public.shopping_items
for select to authenticated using (private.is_household_member(household_id));
create policy "members create shopping items" on public.shopping_items
for insert to authenticated with check (
  private.is_household_member(household_id) and created_by = (select auth.uid())
);
create policy "members delete shopping items" on public.shopping_items
for delete to authenticated using (private.is_household_member(household_id));

create policy "members read household events" on public.household_events
for select to authenticated using (private.is_household_member(household_id));
create policy "members create household events" on public.household_events
for insert to authenticated with check (
  private.is_household_member(household_id) and created_by = (select auth.uid())
);
create policy "members delete household events" on public.household_events
for delete to authenticated using (private.is_household_member(household_id));
