-- Capture key product events for historical admin analytics.
create or replace function private.capture_admin_app_event()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
begin
  if tg_table_name = 'profiles' then
    insert into public.admin_app_events(user_id,event_name,metadata)
    values (new.user_id,'user_registered','{}'::jsonb);
    return new;
  elsif tg_table_name = 'households' then
    insert into public.admin_app_events(user_id,event_name,metadata)
    values (new.owner_user_id,'household_created',jsonb_build_object('plan_code',new.plan_code));
    return new;
  elsif tg_table_name = 'store_transactions' then
    if new.status = 'verified' and (tg_op = 'INSERT' or old.status is distinct from new.status) then
      insert into public.admin_app_events(user_id,event_name,metadata)
      values (new.user_id,'purchase_verified',jsonb_build_object('store',new.store,'product_id',new.product_id));
    end if;
    return new;
  end if;
  return new;
end;
$function$;

revoke all on function private.capture_admin_app_event() from public,anon,authenticated;
drop trigger if exists admin_event_profile_created on public.profiles;
create trigger admin_event_profile_created after insert on public.profiles
for each row execute function private.capture_admin_app_event();
drop trigger if exists admin_event_household_created on public.households;
create trigger admin_event_household_created after insert on public.households
for each row execute function private.capture_admin_app_event();
drop trigger if exists admin_event_purchase_verified on public.store_transactions;
create trigger admin_event_purchase_verified after insert or update of status on public.store_transactions
for each row execute function private.capture_admin_app_event();
