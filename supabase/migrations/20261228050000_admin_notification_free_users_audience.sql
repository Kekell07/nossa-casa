alter table public.admin_notification_campaigns
  drop constraint if exists admin_notification_campaigns_audience_check;

alter table public.admin_notification_campaigns
  add constraint admin_notification_campaigns_audience_check
  check (audience in ('all','active_subscribers','free_users','new_users','inactive_users','admins_only'));

create or replace function private.admin_dispatch_scheduled_campaigns()
returns void
language plpgsql
security definer
set search_path = ''
as $function$
declare
  campaign_row record;
  recipient_row record;
  new_notification_id uuid;
  total_recipients integer;
begin
  for campaign_row in
    select id,title,body,audience
    from public.admin_notification_campaigns
    where status='scheduled' and scheduled_at<=now()
    order by scheduled_at
    for update skip locked
    limit 5
  loop
    update public.admin_notification_campaigns
      set status='processing',updated_at=now()
      where id=campaign_row.id;

    insert into public.admin_notification_recipients(campaign_id,user_id,status)
    select campaign_row.id,u.id,'pending'
    from auth.users u
    join public.profiles p on p.user_id=u.id
    where (u.banned_until is null or u.banned_until<=now())
      and (
        campaign_row.audience='all'
        or (campaign_row.audience='active_subscribers' and exists (
          select 1 from public.store_transactions st
          where st.user_id=u.id
            and st.subscription_status='active'
            and (st.expires_at is null or st.expires_at>now())
        ))
        or (campaign_row.audience='free_users' and not exists (
          select 1
          from public.store_transactions st
          join public.store_products sp on sp.id=st.product_id
          where st.user_id=u.id
            and st.status='verified'
            and st.refunded_at is null
            and sp.product_kind='plan'
            and (
              (sp.recurring=true and st.subscription_status='active'
                and (st.expires_at is null or st.expires_at>now()))
              or sp.recurring=false
            )
        ))
        or (campaign_row.audience='new_users' and u.created_at>=now()-interval '30 days')
        or (campaign_row.audience='inactive_users' and (u.last_sign_in_at is null or u.last_sign_in_at<now()-interval '30 days'))
        or (campaign_row.audience='admins_only' and exists (
          select 1 from private.platform_admins pa
          where pa.user_id=u.id and pa.active=true
        ))
      )
    on conflict (campaign_id,user_id) do nothing;

    for recipient_row in
      select id,user_id
      from public.admin_notification_recipients
      where campaign_id=campaign_row.id
        and notification_id is null
        and status='pending'
      order by created_at
      for update skip locked
    loop
      insert into public.notifications(user_id,category,event_type,title,body,data)
      values(
        recipient_row.user_id,
        'system',
        'admin_announcement',
        campaign_row.title,
        campaign_row.body,
        jsonb_build_object('campaign_id',campaign_row.id::text)
      )
      returning id into new_notification_id;

      update public.admin_notification_recipients
        set notification_id=new_notification_id,status='queued'
        where id=recipient_row.id;
    end loop;

    select count(*) into total_recipients
    from public.admin_notification_recipients
    where campaign_id=campaign_row.id;

    update public.admin_notification_campaigns
      set status='sent',sent_at=now(),recipient_count=total_recipients,updated_at=now()
      where id=campaign_row.id;
  end loop;

  update public.admin_notification_recipients recipient
    set status='delivered'
    from public.notifications n
    where recipient.notification_id=n.id
      and n.push_sent_at is not null
      and recipient.status='queued';
end;
$function$;

revoke all on function private.admin_dispatch_scheduled_campaigns() from public,anon,authenticated;
grant execute on function private.admin_dispatch_scheduled_campaigns() to service_role;
