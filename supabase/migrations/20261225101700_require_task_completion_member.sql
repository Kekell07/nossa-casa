-- Require an explicit active household member as the person who completed a task.
create or replace function private.track_household_task_completion()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
begin
  if tg_op = 'INSERT' then
    if new.is_done then
      if auth.uid() is null or not private.is_household_member(new.household_id) then
        raise exception 'authenticated_household_member_required_to_complete_task' using errcode = '42501';
      end if;
      if new.completed_by is null or not exists (
        select 1
        from public.household_members member
        where member.household_id = new.household_id
          and member.user_id = new.completed_by
          and member.status = 'active'
      ) then
        raise exception 'valid_task_completer_required' using errcode = '23514';
      end if;
      new.completed_at := pg_catalog.now();
    else
      new.completed_by := null;
      new.completed_at := null;
    end if;
    return new;
  end if;

  if not old.is_done and new.is_done then
    if auth.uid() is null or not private.is_household_member(new.household_id) then
      raise exception 'authenticated_household_member_required_to_complete_task' using errcode = '42501';
    end if;
    if new.completed_by is null or not exists (
      select 1
      from public.household_members member
      where member.household_id = new.household_id
        and member.user_id = new.completed_by
        and member.status = 'active'
    ) then
      raise exception 'valid_task_completer_required' using errcode = '23514';
    end if;
    new.completed_at := pg_catalog.now();
  elsif old.is_done and not new.is_done then
    new.completed_by := null;
    new.completed_at := null;
  elsif old.is_done and new.is_done then
    -- Keep the original completion attribution immutable after completion.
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
