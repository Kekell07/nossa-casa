create table if not exists public.household_expenses (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  title text not null check (length(trim(title)) between 1 and 160),
  amount_minor bigint not null check (amount_minor > 0),
  category text not null default 'Outros' check (length(trim(category)) between 1 and 60),
  expense_date date not null default current_date,
  due_date date,
  is_paid boolean not null default false,
  paid_at timestamptz,
  created_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists household_expenses_household_date_idx on public.household_expenses(household_id, expense_date desc);
create index if not exists household_expenses_created_by_idx on public.household_expenses(created_by);
alter table public.household_expenses enable row level security;
grant select, insert, update, delete on public.household_expenses to authenticated;
create policy "members read household expenses" on public.household_expenses for select to authenticated using (private.is_household_member(household_id));
create policy "members create household expenses" on public.household_expenses for insert to authenticated with check (private.is_household_member(household_id) and created_by = (select auth.uid()));
create policy "members update household expenses" on public.household_expenses for update to authenticated using (private.is_household_member(household_id)) with check (private.is_household_member(household_id));
create policy "members delete household expenses" on public.household_expenses for delete to authenticated using (private.is_household_member(household_id));

create table if not exists public.household_budgets (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  category text not null check (length(trim(category)) between 1 and 60),
  month_start date not null check (extract(day from month_start) = 1),
  limit_minor bigint not null check (limit_minor > 0),
  created_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (household_id, category, month_start)
);
create index if not exists household_budgets_household_month_idx on public.household_budgets(household_id, month_start desc);
create index if not exists household_budgets_created_by_idx on public.household_budgets(created_by);
alter table public.household_budgets enable row level security;
grant select, insert, update, delete on public.household_budgets to authenticated;
create policy "members read household budgets" on public.household_budgets for select to authenticated using (private.is_household_member(household_id));
create policy "members create household budgets" on public.household_budgets for insert to authenticated with check (private.is_household_member(household_id) and created_by = (select auth.uid()));
create policy "members update household budgets" on public.household_budgets for update to authenticated using (private.is_household_member(household_id)) with check (private.is_household_member(household_id));
create policy "members delete household budgets" on public.household_budgets for delete to authenticated using (private.is_household_member(household_id));

create table if not exists public.household_habits (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  title text not null check (length(trim(title)) between 1 and 120),
  frequency text not null default 'daily' check (frequency in ('daily','weekly','monthly')),
  active boolean not null default true,
  created_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists household_habits_household_active_idx on public.household_habits(household_id, active);
create index if not exists household_habits_created_by_idx on public.household_habits(created_by);
alter table public.household_habits enable row level security;
grant select, insert, update, delete on public.household_habits to authenticated;
create policy "members read household habits" on public.household_habits for select to authenticated using (private.is_household_member(household_id));
create policy "members create household habits" on public.household_habits for insert to authenticated with check (private.is_household_member(household_id) and created_by = (select auth.uid()));
create policy "members update household habits" on public.household_habits for update to authenticated using (private.is_household_member(household_id)) with check (private.is_household_member(household_id));
create policy "members delete household habits" on public.household_habits for delete to authenticated using (private.is_household_member(household_id));

create table if not exists public.household_habit_completions (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  habit_id uuid not null references public.household_habits(id) on delete cascade,
  completed_on date not null default current_date,
  completed_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now(),
  unique (habit_id, completed_on, completed_by)
);
create index if not exists household_habit_completions_household_date_idx on public.household_habit_completions(household_id, completed_on desc);
create index if not exists household_habit_completions_habit_idx on public.household_habit_completions(habit_id);
create index if not exists household_habit_completions_created_by_idx on public.household_habit_completions(completed_by);
alter table public.household_habit_completions enable row level security;
grant select, insert, delete on public.household_habit_completions to authenticated;
create policy "members read habit completions" on public.household_habit_completions for select to authenticated using (private.is_household_member(household_id));
create policy "members create habit completions" on public.household_habit_completions for insert to authenticated with check (private.is_household_member(household_id) and completed_by = (select auth.uid()));
create policy "members delete habit completions" on public.household_habit_completions for delete to authenticated using (private.is_household_member(household_id));

alter publication supabase_realtime add table public.household_expenses;
alter publication supabase_realtime add table public.household_budgets;
alter publication supabase_realtime add table public.household_habits;
alter publication supabase_realtime add table public.household_habit_completions;
