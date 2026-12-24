alter table public.household_tasks
  add column if not exists completed_by uuid references auth.users(id) on delete set null,
  add column if not exists completed_at timestamptz;

create index if not exists household_tasks_completed_at_idx
  on public.household_tasks (household_id, completed_at desc)
  where is_done = true and completed_at is not null;

create or replace function private.track_household_task_completion()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if tg_op = 'INSERT' then
    if new.is_done then
      if auth.uid() is null then
        raise exception 'authenticated_user_required_to_complete_task' using errcode = '42501';
      end if;
      new.completed_by := auth.uid();
      new.completed_at := pg_catalog.now();
    else
      new.completed_by := null;
      new.completed_at := null;
    end if;
    return new;
  end if;

  if not old.is_done and new.is_done then
    if auth.uid() is null then
      raise exception 'authenticated_user_required_to_complete_task' using errcode = '42501';
    end if;
    new.completed_by := auth.uid();
    new.completed_at := pg_catalog.now();
  elsif old.is_done and not new.is_done then
    new.completed_by := null;
    new.completed_at := null;
  elsif old.is_done and new.is_done then
    -- Keep the original actor and timestamp; clients cannot rewrite attribution.
    new.completed_by := old.completed_by;
    new.completed_at := old.completed_at;
  else
    new.completed_by := null;
    new.completed_at := null;
  end if;

  return new;
end;
$$;

revoke all on function private.track_household_task_completion() from public, anon, authenticated;

drop trigger if exists track_household_task_completion on public.household_tasks;
create trigger track_household_task_completion
before insert or update of is_done, completed_by, completed_at
on public.household_tasks
for each row
execute function private.track_household_task_completion();
