create table if not exists public.user_notification_preferences (
  user_id uuid primary key references auth.users(id) on delete cascade,
  tasks boolean not null default true,
  finance boolean not null default true,
  agenda boolean not null default true,
  messages boolean not null default true,
  shopping boolean not null default true,
  updated_at timestamptz not null default now()
);
create table if not exists public.device_push_tokens (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  token text not null unique,
  platform text not null default 'android' check (platform in ('android')),
  active boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now()
);
create index if not exists device_push_tokens_user_active_idx on public.device_push_tokens(user_id) where active = true;
create table if not exists public.notifications (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  household_id uuid references public.households(id) on delete cascade,
  category text not null check (category in ('tasks','finance','agenda','messages','shopping','system')),
  event_type text not null,
  title text not null,
  body text not null,
  data jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  read_at timestamptz,
  push_sent_at timestamptz
);
create index if not exists notifications_user_created_idx on public.notifications(user_id, created_at desc);
create index if not exists notifications_push_pending_idx on public.notifications(created_at) where push_sent_at is null;
alter table public.user_notification_preferences enable row level security;
alter table public.device_push_tokens enable row level security;
alter table public.notifications enable row level security;
drop policy if exists "users manage own notification preferences" on public.user_notification_preferences;
create policy "users manage own notification preferences" on public.user_notification_preferences for all to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
drop policy if exists "users manage own push tokens" on public.device_push_tokens;
create policy "users manage own push tokens" on public.device_push_tokens for all to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
drop policy if exists "users read own notifications" on public.notifications;
create policy "users read own notifications" on public.notifications for select to authenticated using (user_id = (select auth.uid()));
drop policy if exists "users mark own notifications read" on public.notifications;
create policy "users mark own notifications read" on public.notifications for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
grant select, insert, update, delete on public.user_notification_preferences to authenticated;
grant select, insert, update, delete on public.device_push_tokens to authenticated;
grant select, update on public.notifications to authenticated;
revoke all on public.notifications from anon;
revoke all on public.device_push_tokens from anon;
revoke all on public.user_notification_preferences from anon;

create or replace function private.create_household_notification(
  p_household_id uuid, p_actor_id uuid, p_category text, p_event_type text,
  p_title text, p_body text, p_data jsonb default '{}'::jsonb, p_recipient_id uuid default null
) returns void language plpgsql security definer set search_path = '' as $$
declare member_record record; enabled_for_category boolean;
begin
  for member_record in
    select hm.user_id from public.household_members hm
    where hm.household_id = p_household_id and hm.status = 'active'
      and hm.user_id <> coalesce(p_actor_id, '00000000-0000-0000-0000-000000000000'::uuid)
      and (p_recipient_id is null or hm.user_id = p_recipient_id)
  loop
    select case p_category
      when 'tasks' then coalesce(np.tasks, true)
      when 'finance' then coalesce(np.finance, true)
      when 'agenda' then coalesce(np.agenda, true)
      when 'messages' then coalesce(np.messages, true)
      when 'shopping' then coalesce(np.shopping, true)
      else true end
    into enabled_for_category
    from (select 1) seed
    left join public.user_notification_preferences np on np.user_id = member_record.user_id;
    if coalesce(enabled_for_category, true) then
      insert into public.notifications(user_id, household_id, category, event_type, title, body, data)
      values (member_record.user_id, p_household_id, p_category, p_event_type, left(p_title,80), left(p_body,180), coalesce(p_data,'{}'::jsonb));
    end if;
  end loop;
end; $$;

create or replace function private.notify_task_change() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'INSERT' then
    perform private.create_household_notification(new.household_id,new.created_by,'tasks','task_created','Nova tarefa na casa','Uma tarefa foi adicionada à rotina da casa.',jsonb_build_object('screen','tasks','item_id',new.id),case when new.assigned_to is not null and new.assigned_to <> new.created_by then new.assigned_to else null end);
  elsif old.is_done is distinct from new.is_done then
    perform private.create_household_notification(new.household_id,coalesce(new.completed_by,new.created_by),'tasks',case when new.is_done then 'task_completed' else 'task_reopened' end,case when new.is_done then 'Tarefa concluída' else 'Tarefa reaberta' end,case when new.is_done then 'Uma tarefa da casa foi concluída.' else 'Uma tarefa voltou para a lista.' end,jsonb_build_object('screen','tasks','item_id',new.id));
  end if; return new;
end; $$;
create or replace function private.notify_event_created() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  perform private.create_household_notification(new.household_id,new.created_by,'agenda','event_created','Novo compromisso','Um compromisso foi adicionado à agenda da casa.',jsonb_build_object('screen','agenda','item_id',new.id)); return new;
end; $$;
create or replace function private.notify_expense_change() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'INSERT' then
    perform private.create_household_notification(new.household_id,new.created_by,'finance','expense_created','Nova despesa registrada','Uma despesa foi adicionada às finanças da casa.',jsonb_build_object('screen','finance','item_id',new.id));
  elsif old.is_paid is distinct from new.is_paid then
    perform private.create_household_notification(new.household_id,new.created_by,'finance',case when new.is_paid then 'expense_paid' else 'expense_unpaid' end,case when new.is_paid then 'Pagamento registrado' else 'Pagamento atualizado' end,case when new.is_paid then 'Uma despesa foi marcada como paga.' else 'O status de uma despesa foi alterado.' end,jsonb_build_object('screen','finance','item_id',new.id));
  end if; return new;
end; $$;
create or replace function private.notify_message_created() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  perform private.create_household_notification(new.household_id,new.sender_id,'messages','message_created','Nova mensagem','Alguém enviou uma mensagem no espaço da família.',jsonb_build_object('screen','messages','item_id',new.id)); return new;
end; $$;
create or replace function private.notify_shopping_item_created() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  perform private.create_household_notification(new.household_id,new.created_by,'shopping','shopping_item_created','Item na lista de compras','Um item foi adicionado à lista de compras.',jsonb_build_object('screen','shopping','item_id',new.id)); return new;
end; $$;
drop trigger if exists household_tasks_notify on public.household_tasks;
create trigger household_tasks_notify after insert or update of is_done on public.household_tasks for each row execute function private.notify_task_change();
drop trigger if exists household_events_notify on public.household_events;
create trigger household_events_notify after insert on public.household_events for each row execute function private.notify_event_created();
drop trigger if exists household_expenses_notify on public.household_expenses;
create trigger household_expenses_notify after insert or update of is_paid on public.household_expenses for each row execute function private.notify_expense_change();
drop trigger if exists household_messages_notify on public.household_messages;
create trigger household_messages_notify after insert on public.household_messages for each row execute function private.notify_message_created();
drop trigger if exists shopping_items_notify on public.shopping_items;
create trigger shopping_items_notify after insert on public.shopping_items for each row execute function private.notify_shopping_item_created();
revoke all on function private.create_household_notification(uuid,uuid,text,text,text,text,jsonb,uuid) from public,anon,authenticated;
revoke all on function private.notify_task_change() from public,anon,authenticated;
revoke all on function private.notify_event_created() from public,anon,authenticated;
revoke all on function private.notify_expense_change() from public,anon,authenticated;
revoke all on function private.notify_message_created() from public,anon,authenticated;
revoke all on function private.notify_shopping_item_created() from public,anon,authenticated;
