-- Mark 2: official subscription pricing and complete notification categories.
-- Vault secrets project_url and secret_key are provisioned separately in the live project.
alter table public.user_notification_preferences
  add column if not exists habits boolean not null default true,
  add column if not exists household boolean not null default true;

alter table public.notifications
  drop constraint if exists notifications_category_check;
alter table public.notifications
  add constraint notifications_category_check
  check (category = any (array['tasks','finance','agenda','messages','shopping','habits','household','system']));

update public.store_products set amount_minor = case id
  when 'nc_casal_monthly' then 1290
  when 'nc_casal_yearly' then 12900
  when 'nc_familia_monthly' then 1990
  when 'nc_familia_yearly' then 19900
  when 'nc_extra_member_monthly' then 590
  else amount_minor
end
where id in ('nc_casal_monthly','nc_casal_yearly','nc_familia_monthly','nc_familia_yearly','nc_extra_member_monthly');

create or replace function private.create_household_notification(
  p_household_id uuid,
  p_actor_id uuid,
  p_category text,
  p_event_type text,
  p_title text,
  p_body text,
  p_data jsonb default '{}'::jsonb,
  p_recipient_id uuid default null
) returns void
language plpgsql
security definer
set search_path to ''
as $$
declare
  member_record record;
  enabled_for_category boolean;
begin
  for member_record in
    select hm.user_id
    from public.household_members hm
    where hm.household_id = p_household_id
      and hm.status = 'active'
      and hm.user_id <> coalesce(p_actor_id, '00000000-0000-0000-0000-000000000000'::uuid)
      and (p_recipient_id is null or hm.user_id = p_recipient_id)
  loop
    select case p_category
      when 'tasks' then coalesce(np.tasks, true)
      when 'finance' then coalesce(np.finance, true)
      when 'agenda' then coalesce(np.agenda, true)
      when 'messages' then coalesce(np.messages, true)
      when 'shopping' then coalesce(np.shopping, true)
      when 'habits' then coalesce(np.habits, true)
      when 'household' then coalesce(np.household, true)
      else true
    end into enabled_for_category
    from (select 1) seed
    left join public.user_notification_preferences np on np.user_id = member_record.user_id;

    if coalesce(enabled_for_category, true) then
      insert into public.notifications(user_id, household_id, category, event_type, title, body, data)
      values (
        member_record.user_id, p_household_id, p_category, p_event_type,
        left(p_title, 80), left(p_body, 180), coalesce(p_data, '{}'::jsonb)
      );
    end if;
  end loop;
end;
$$;

create or replace function private.notify_event_created()
returns trigger
language plpgsql
security definer
set search_path to ''
as $$
begin
  perform private.create_household_notification(
    new.household_id, new.created_by, 'household', 'household_activity_created',
    'Nova atividade doméstica', 'Uma atividade foi adicionada à organização da casa.',
    jsonb_build_object('screen','agenda','item_id',new.id)
  );
  return new;
end;
$$;

create or replace function private.notify_habit_created()
returns trigger
language plpgsql
security definer
set search_path to ''
as $$
begin
  if new.active then
    perform private.create_household_notification(
      new.household_id, new.created_by, 'habits', 'habit_created',
      'Novo hábito da casa', 'Um novo hábito foi adicionado à rotina compartilhada.',
      jsonb_build_object('screen','habits','item_id',new.id)
    );
  end if;
  return new;
end;
$$;

create or replace function private.notify_habit_completed()
returns trigger
language plpgsql
security definer
set search_path to ''
as $$
declare
  habit_title text;
begin
  select h.title into habit_title
  from public.household_habits h
  where h.id = new.habit_id and h.household_id = new.household_id;

  perform private.create_household_notification(
    new.household_id, new.completed_by, 'habits', 'habit_completed',
    'Hábito concluído', coalesce('Um hábito foi concluído: ' || nullif(habit_title,''), 'Um hábito da casa foi concluído.'),
    jsonb_build_object('screen','habits','item_id',new.habit_id,'completed_on',new.completed_on)
  );
  return new;
end;
$$;

drop trigger if exists household_habits_notify on public.household_habits;
create trigger household_habits_notify
after insert on public.household_habits
for each row execute function private.notify_habit_created();

drop trigger if exists household_habit_completions_notify on public.household_habit_completions;
create trigger household_habit_completions_notify
after insert on public.household_habit_completions
for each row execute function private.notify_habit_completed();

create or replace function private.call_nossa_casa_push()
returns trigger
language plpgsql
security definer
set search_path to ''
as $$
begin
  perform net.http_post(
    url := (select decrypted_secret from vault.decrypted_secrets where name = 'project_url') || '/functions/v1/nossa-casa-send-push',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'Authorization', 'Bearer ' || (select decrypted_secret from vault.decrypted_secrets where name = 'secret_key')
    ),
    body := jsonb_build_object(
      'type', tg_op,
      'table', tg_table_name,
      'schema', tg_table_schema,
      'record', to_jsonb(new),
      'old_record', null
    )
  );
  return new;
end;
$$;

drop trigger if exists "nossa-casa-push" on public.notifications;
create trigger "nossa-casa-push"
after insert on public.notifications
for each row execute function private.call_nossa_casa_push();
