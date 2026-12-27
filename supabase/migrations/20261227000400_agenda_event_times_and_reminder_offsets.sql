alter table public.household_events
    add column if not exists event_time time,
    add column if not exists reminder_minutes_before integer;

-- Existing reminders keep their current 9:00 schedule after upgrading.
update public.household_events
set event_time = time '09:00'
where is_reminder = true and event_time is null;

update public.household_events
set reminder_minutes_before = 0
where is_reminder = true and reminder_minutes_before is null;

alter table public.household_events
    drop constraint if exists household_events_reminder_minutes_before_check;

alter table public.household_events
    add constraint household_events_reminder_minutes_before_check
    check (reminder_minutes_before is null or reminder_minutes_before between 0 and 10080);

comment on column public.household_events.event_time is
    'Local wall-clock time for the household agenda event.';
comment on column public.household_events.reminder_minutes_before is
    'Optional local notification lead time in minutes. Null means no reminder.';
