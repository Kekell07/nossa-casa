-- Keep every agenda event under the Agenda notification preference.
create or replace function private.notify_event_created()
returns trigger
language plpgsql
security definer
set search_path to ''
as $$
begin
  perform private.create_household_notification(
    new.household_id, new.created_by, 'agenda', 'agenda_event_created',
    'Novo compromisso na agenda', 'Um novo compromisso foi adicionado à agenda da casa.',
    jsonb_build_object('screen','agenda','item_id',new.id)
  );
  return new;
end;
$$;

-- Retry unsent push notifications when a device token becomes available or
-- Firebase has a temporary delivery failure. Only recent notifications and
-- users with at least one active device are retried.
create or replace function private.retry_pending_nossa_casa_push()
returns void
language plpgsql
security definer
set search_path to ''
as $$
declare
  notification_record record;
  function_url text;
  function_secret text;
begin
  select decrypted_secret into function_url
  from vault.decrypted_secrets where name = 'project_url';
  select decrypted_secret into function_secret
  from vault.decrypted_secrets where name = 'secret_key';

  if coalesce(function_url, '') = '' or coalesce(function_secret, '') = '' then
    raise warning 'Nossa Casa push retry is missing Vault configuration';
    return;
  end if;

  for notification_record in
    select n.id, n.user_id, n.title, n.body, n.data
    from public.notifications n
    where n.push_sent_at is null
      and n.created_at >= now() - interval '48 hours'
      and exists (
        select 1 from public.device_push_tokens t
        where t.user_id = n.user_id and t.active = true
      )
    order by n.created_at asc
    limit 100
  loop
    perform net.http_post(
      url := function_url || '/functions/v1/nossa-casa-send-push',
      headers := jsonb_build_object(
        'Content-Type', 'application/json',
        'Authorization', 'Bearer ' || function_secret
      ),
      body := jsonb_build_object(
        'type', 'INSERT',
        'table', 'notifications',
        'schema', 'public',
        'record', jsonb_build_object(
          'id', notification_record.id,
          'user_id', notification_record.user_id,
          'title', notification_record.title,
          'body', notification_record.body,
          'data', notification_record.data
        )
      )
    );
  end loop;
end;
$$;

select cron.unschedule(jobid)
from cron.job
where jobname = 'nossa-casa-retry-pending-push';

select cron.schedule(
  'nossa-casa-retry-pending-push',
  '*/5 * * * *',
  'select private.retry_pending_nossa_casa_push();'
);
