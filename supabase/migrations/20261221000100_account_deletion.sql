-- Account deletion for Nossa Casa only. Other products sharing this Supabase project are untouched.
create or replace function public.delete_my_nossa_casa_data()
returns void
language plpgsql
security definer
set search_path = public, private, auth
as $$
declare
  p_user_id uuid;
  owned record;
  successor uuid;
  has_financial_history boolean;
  deleted_owner constant uuid := '00000000-0000-0000-0000-000000000000';
begin
  p_user_id := auth.uid();
  if p_user_id is null then raise exception 'authentication_required'; end if;

  for owned in select id from public.households where owner_user_id = p_user_id loop
    successor := null;
    select hm.user_id into successor
    from public.household_members hm
    where hm.household_id = owned.id and hm.user_id <> p_user_id and hm.status = 'active'
    order by case when hm.role = 'admin' then 0 else 1 end,
             hm.joined_at asc nulls last, hm.created_at asc
    limit 1;

    if successor is not null then
      update public.households set owner_user_id = successor, updated_at = now() where id = owned.id;
      update public.household_members set role = 'admin' where household_id = owned.id and user_id = successor;
    else
      select exists(select 1 from public.payment_attempts pa where pa.household_id = owned.id)
          or exists(select 1 from public.store_transactions st where st.household_id = owned.id)
      into has_financial_history;

      if has_financial_history then
        delete from public.household_habit_completions where household_id = owned.id;
        delete from public.household_habits where household_id = owned.id;
        delete from public.household_tasks where household_id = owned.id;
        delete from public.shopping_items where household_id = owned.id;
        delete from public.household_events where household_id = owned.id;
        delete from public.household_expenses where household_id = owned.id;
        delete from public.household_budgets where household_id = owned.id;
        delete from public.household_invites where household_id = owned.id;
        delete from public.household_member_blocks where household_id = owned.id;
        delete from public.household_members where household_id = owned.id;
        update public.households set owner_user_id = deleted_owner, name = 'Residência encerrada',
          plan_code = 'individual', updated_at = now() where id = owned.id;
      else
        delete from public.households where id = owned.id;
      end if;
    end if;
  end loop;

  delete from public.household_members where user_id = p_user_id;

  update public.household_tasks set created_by = deleted_owner where created_by = p_user_id;
  update public.shopping_items set created_by = deleted_owner where created_by = p_user_id;
  update public.household_events set created_by = deleted_owner where created_by = p_user_id;
  update public.household_expenses set created_by = deleted_owner where created_by = p_user_id;
  update public.household_budgets set created_by = deleted_owner where created_by = p_user_id;
  update public.household_habits set created_by = deleted_owner where created_by = p_user_id;
  update public.household_habit_completions set completed_by = deleted_owner where completed_by = p_user_id;

  delete from public.household_invites where invited_by = p_user_id;
  update public.household_invites set accepted_by = null where accepted_by = p_user_id;
  delete from public.household_member_blocks where user_id = p_user_id or blocked_by = p_user_id;

  update public.payment_attempts set user_id = deleted_owner where user_id = p_user_id;
  update public.store_transactions set user_id = deleted_owner where user_id = p_user_id;
  delete from public.profiles where user_id = p_user_id;
end;
$$;

revoke all on function public.delete_my_nossa_casa_data() from public, anon;
grant execute on function public.delete_my_nossa_casa_data() to authenticated;
