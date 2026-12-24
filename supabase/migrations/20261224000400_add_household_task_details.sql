alter table public.household_tasks
  add column if not exists due_date date,
  add column if not exists priority text not null default 'normal',
  add column if not exists assigned_to uuid references auth.users(id) on delete set null;

do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'household_tasks_priority_check' and conrelid = 'public.household_tasks'::regclass) then
    alter table public.household_tasks add constraint household_tasks_priority_check check (priority in ('low', 'normal', 'high'));
  end if;
end $$;

create index if not exists household_tasks_household_due_idx on public.household_tasks(household_id, due_date) where is_done = false;
create index if not exists household_tasks_assigned_to_idx on public.household_tasks(assigned_to) where assigned_to is not null;

create or replace function private.validate_household_task_assignee()
returns trigger language plpgsql security definer set search_path = ''
as $$
begin
  if new.assigned_to is not null and not exists (
    select 1 from public.household_members hm
    where hm.household_id = new.household_id and hm.user_id = new.assigned_to and hm.status = 'active'
  ) then
    raise exception 'task_assignee_must_be_active_household_member' using errcode = '23514';
  end if;
  return new;
end;
$$;

revoke all on function private.validate_household_task_assignee() from public, anon, authenticated;
drop trigger if exists validate_household_task_assignee on public.household_tasks;
create trigger validate_household_task_assignee before insert or update of household_id, assigned_to
on public.household_tasks for each row execute function private.validate_household_task_assignee();