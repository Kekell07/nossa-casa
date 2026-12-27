create or replace function public.admin_list_cost_entries()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce(jsonb_agg(to_jsonb(c) order by c.effective_on desc, c.created_at desc), '[]'::jsonb)
  from private.admin_cost_entries c;
$$;

create or replace function public.admin_save_cost_entry(
  p_id uuid, p_description text, p_category text, p_amount_minor bigint,
  p_effective_on date, p_recurrence text, p_notes text, p_actor uuid
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare v_row private.admin_cost_entries;
begin
  if p_actor is null or p_description is null
    or length(trim(p_description)) not between 2 and 240
    or p_category not in ('infrastructure','platform','domain','email','notifications','tools','taxes','accounting','other')
    or p_amount_minor is null or p_amount_minor < 0
    or p_effective_on is null
    or p_recurrence not in ('one_time','monthly','annual')
  then raise exception 'invalid_cost_data' using errcode = '22023'; end if;

  if p_id is null then
    insert into private.admin_cost_entries (description,category,amount_minor,effective_on,recurrence,notes,created_by,updated_by)
    values (trim(p_description),p_category,p_amount_minor,p_effective_on,p_recurrence,nullif(trim(coalesce(p_notes,'')),''),p_actor,p_actor)
    returning * into v_row;
    insert into private.platform_admin_audit_log (actor_user_id,action,resource_type,resource_id,metadata)
    values (p_actor,'admin.cost.created','admin_cost_entry',v_row.id::text,jsonb_build_object('category',p_category,'amount_minor',p_amount_minor));
  else
    update private.admin_cost_entries
    set description=trim(p_description),category=p_category,amount_minor=p_amount_minor,effective_on=p_effective_on,
        recurrence=p_recurrence,notes=nullif(trim(coalesce(p_notes,'')),''),updated_by=p_actor,updated_at=now()
    where id=p_id returning * into v_row;
    if not found then raise exception 'cost_entry_not_found' using errcode = 'P0002'; end if;
    insert into private.platform_admin_audit_log (actor_user_id,action,resource_type,resource_id,metadata)
    values (p_actor,'admin.cost.updated','admin_cost_entry',v_row.id::text,jsonb_build_object('category',p_category,'amount_minor',p_amount_minor));
  end if;
  return to_jsonb(v_row);
end;
$$;

create or replace function public.admin_list_audit_entries(p_limit integer default 50)
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce(jsonb_agg(to_jsonb(a) order by a.created_at desc),'[]'::jsonb)
  from (
    select id,actor_user_id,action,resource_type,resource_id,metadata,created_at
    from private.platform_admin_audit_log order by created_at desc
    limit greatest(1,least(coalesce(p_limit,50),100))
  ) a;
$$;

revoke all on function public.admin_list_cost_entries() from public,anon,authenticated;
revoke all on function public.admin_save_cost_entry(uuid,text,text,bigint,date,text,text,uuid) from public,anon,authenticated;
revoke all on function public.admin_list_audit_entries(integer) from public,anon,authenticated;
grant execute on function public.admin_list_cost_entries() to service_role;
grant execute on function public.admin_save_cost_entry(uuid,text,text,bigint,date,text,text,uuid) to service_role;
grant execute on function public.admin_list_audit_entries(integer) to service_role;
