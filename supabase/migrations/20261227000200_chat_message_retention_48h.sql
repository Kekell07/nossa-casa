-- Remove household chat messages once they are older than 48 hours.
-- The database scheduler runs every five minutes, so deletion occurs within five minutes of expiry.

create extension if not exists pg_cron with schema pg_catalog;

create schema if not exists private;

create or replace function private.cleanup_expired_household_messages()
returns bigint
language plpgsql
set search_path = ''
as $$
declare
  deleted_count bigint;
begin
  delete from public.household_messages
  where created_at <= now() - interval '48 hours';

  get diagnostics deleted_count = row_count;
  return deleted_count;
end;
$$;

revoke all on function private.cleanup_expired_household_messages() from public, anon, authenticated;

select cron.schedule(
  'nossa-casa-chat-retention-48h',
  '*/5 * * * *',
  'select private.cleanup_expired_household_messages();'
);
