-- Household finance foundation: per-member net income and per-expense contribution allocation.
-- The schema is intentionally not capped at a fixed member count.
create table if not exists public.household_member_financial_profiles (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  net_income_minor bigint not null default 0 check (net_income_minor >= 0),
  currency_code text not null default 'BRL' check (currency_code = 'BRL'),
  updated_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (household_id, user_id)
);
create index if not exists household_member_financial_profiles_household_idx
  on public.household_member_financial_profiles(household_id);

alter table public.household_member_financial_profiles enable row level security;
grant select, insert, update, delete on public.household_member_financial_profiles to authenticated;
create policy "members read household financial profiles"
  on public.household_member_financial_profiles for select to authenticated
  using (private.is_household_member(household_id));
create policy "members create own financial profile"
  on public.household_member_financial_profiles for insert to authenticated
  with check (
    private.is_household_member(household_id)
    and user_id = (select auth.uid())
    and updated_by = (select auth.uid())
  );
create policy "members update own financial profile"
  on public.household_member_financial_profiles for update to authenticated
  using (private.is_household_member(household_id) and user_id = (select auth.uid()))
  with check (
    private.is_household_member(household_id)
    and user_id = (select auth.uid())
    and updated_by = (select auth.uid())
  );
create policy "members delete own financial profile"
  on public.household_member_financial_profiles for delete to authenticated
  using (private.is_household_member(household_id) and user_id = (select auth.uid()));

create table if not exists public.household_finance_settings (
  household_id uuid primary key references public.households(id) on delete cascade,
  division_model_key text not null default 'assigned_bills',
  custom_rules jsonb not null default '{}'::jsonb,
  updated_by uuid not null references auth.users(id) on delete restrict,
  updated_at timestamptz not null default now(),
  constraint household_finance_settings_model_key_length
    check (length(trim(division_model_key)) between 1 and 80)
);
alter table public.household_finance_settings enable row level security;
grant select, insert, update, delete on public.household_finance_settings to authenticated;
create policy "members read household finance settings"
  on public.household_finance_settings for select to authenticated
  using (private.is_household_member(household_id));
create policy "members manage household finance settings"
  on public.household_finance_settings for all to authenticated
  using (private.is_household_member(household_id))
  with check (
    private.is_household_member(household_id)
    and updated_by = (select auth.uid())
    and (
      division_model_key = 'assigned_bills'
      or exists (
        select 1 from public.households h
        where h.id = household_finance_settings.household_id
          and h.plan_code in ('casal', 'familia')
      )
    )
  );

create table if not exists public.household_expense_allocations (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  expense_id uuid not null references public.household_expenses(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  amount_minor bigint not null check (amount_minor >= 0),
  allocation_note text,
  created_by uuid not null references auth.users(id) on delete restrict,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (expense_id, user_id)
);
create index if not exists household_expense_allocations_household_idx
  on public.household_expense_allocations(household_id, expense_id);
create index if not exists household_expense_allocations_user_idx
  on public.household_expense_allocations(household_id, user_id);

alter table public.household_expense_allocations enable row level security;
grant select, insert, update, delete on public.household_expense_allocations to authenticated;
create policy "members read household expense allocations"
  on public.household_expense_allocations for select to authenticated
  using (private.is_household_member(household_id));
create policy "members create household expense allocations"
  on public.household_expense_allocations for insert to authenticated
  with check (
    private.is_household_member(household_id)
    and created_by = (select auth.uid())
    and exists (
      select 1 from public.household_expenses e
      where e.id = expense_id and e.household_id = household_expense_allocations.household_id
    )
  );
create policy "members update household expense allocations"
  on public.household_expense_allocations for update to authenticated
  using (private.is_household_member(household_id))
  with check (
    private.is_household_member(household_id)
    and exists (
      select 1 from public.household_expenses e
      where e.id = expense_id and e.household_id = household_expense_allocations.household_id
    )
  );
create policy "members delete household expense allocations"
  on public.household_expense_allocations for delete to authenticated
  using (private.is_household_member(household_id));

-- Enable realtime for shared finance screens.
alter publication supabase_realtime add table public.household_member_financial_profiles;
alter publication supabase_realtime add table public.household_finance_settings;
alter publication supabase_realtime add table public.household_expense_allocations;
