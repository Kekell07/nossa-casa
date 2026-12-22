-- Distinguish income received from the amount a member chooses to make available
-- for shared household expenses after paying personal bills.
alter table public.household_member_financial_profiles
  add column if not exists monthly_income_minor bigint not null default 0
    check (monthly_income_minor >= 0),
  add column if not exists distributable_income_minor bigint not null default 0
    check (distributable_income_minor >= 0),
  add column if not exists personal_expenses_note text;

comment on column public.household_member_financial_profiles.monthly_income_minor is
  'Monthly income received by this member; not automatically available for household expenses.';
comment on column public.household_member_financial_profiles.distributable_income_minor is
  'Amount this member chooses to make available for shared household expenses after personal bills.';
comment on column public.household_member_financial_profiles.personal_expenses_note is
  'Optional private note for the member about personal expenses; not used in contribution calculations.';
