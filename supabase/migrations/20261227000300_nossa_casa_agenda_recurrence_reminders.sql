alter table public.household_events
  add column if not exists event_date date,
  add column if not exists recurrence text not null default 'none',
  add column if not exists custom_recurrence text,
  add column if not exists is_reminder boolean not null default false;

do $$
begin
  if not exists (
    select 1
    from pg_constraint
    where conname = 'household_events_recurrence_check'
      and conrelid = 'public.household_events'::regclass
  ) then
    alter table public.household_events
      add constraint household_events_recurrence_check
      check (recurrence in ('none', 'daily', 'weekly', 'monthly', 'custom'));
  end if;
end
$$;
