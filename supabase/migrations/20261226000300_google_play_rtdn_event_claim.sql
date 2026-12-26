create or replace function public.claim_google_play_rtdn_event(
  p_event_id text,
  p_event_type text
) returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_status text;
  v_received timestamptz;
begin
  if nullif(trim(p_event_id),'') is null or length(p_event_id)>256 then
    raise exception 'invalid_provider_event_id';
  end if;
  insert into public.provider_events(store,provider_event_id,event_type,processing_status)
  values('google_play',p_event_id,coalesce(nullif(p_event_type,''),'unknown'),'processing')
  on conflict(store,provider_event_id) do nothing;

  select processing_status,received_at into v_status,v_received
  from public.provider_events
  where store='google_play' and provider_event_id=p_event_id
  for update;

  if v_status='processed' then return false; end if;
  if v_status='processing' and v_received > now()-interval '3 minutes' then return false; end if;

  update public.provider_events
  set processing_status='processing',event_type=coalesce(nullif(p_event_type,''),'unknown'),
      received_at=now(),processed_at=null,last_error_code=null
  where store='google_play' and provider_event_id=p_event_id;
  return true;
end;
$$;
revoke all on function public.claim_google_play_rtdn_event(text,text) from public,anon,authenticated;
grant execute on function public.claim_google_play_rtdn_event(text,text) to service_role;
