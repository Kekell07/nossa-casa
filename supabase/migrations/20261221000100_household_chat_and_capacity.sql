-- Private household chat and server-authoritative seat capacity lookup.
create table if not exists public.household_messages (
  id uuid primary key default gen_random_uuid(),
  household_id uuid not null references public.households(id) on delete cascade,
  sender_id uuid not null references auth.users(id) on delete cascade,
  body text not null check (char_length(trim(body)) between 1 and 1000),
  created_at timestamptz not null default now()
);
create index if not exists household_messages_household_created_idx
  on public.household_messages(household_id, created_at);

alter table public.household_messages enable row level security;
revoke all on public.household_messages from anon, authenticated;
grant select, insert on public.household_messages to authenticated;

drop policy if exists "members read household messages" on public.household_messages;
create policy "members read household messages"
on public.household_messages for select to authenticated
using (private.is_household_member(household_id));

drop policy if exists "members send household messages" on public.household_messages;
create policy "members send household messages"
on public.household_messages for insert to authenticated
with check (sender_id = (select auth.uid()) and private.is_household_member(household_id));

create or replace function public.get_household_capacity(target_household uuid)
returns table(plan_code text, base_seats integer, extra_seats integer, occupied_seats integer, available_seats integer)
language plpgsql
security definer
set search_path = ''
as $$
declare
  current_plan text;
  base_count integer;
  extra_count integer;
  occupied_count integer;
begin
  if auth.uid() is null then raise exception 'authentication_required'; end if;
  if not private.is_household_admin(target_household) then raise exception 'admin_required'; end if;

  select h.plan_code into current_plan
  from public.households h where h.id = target_household;
  if current_plan is null then raise exception 'household_not_found'; end if;

  base_count := case current_plan when 'casal' then 2 when 'familia' then 4 else 1 end;

  select coalesce(sum(e.quantity), 0)::integer into extra_count
  from public.entitlements e
  join public.store_transactions st on st.id = e.source_transaction_id and st.status = 'verified'
  join public.store_products sp on sp.id = st.product_id and sp.product_kind = 'seat_addon'
  where e.household_id = target_household
    and e.entitlement_code = 'shared_household'
    and e.active and e.revoked_at is null
    and (e.ends_at is null or e.ends_at > now());

  select
    (select count(*) from public.household_members hm
      where hm.household_id = target_household and hm.status = 'active')
    +
    (select count(*) from public.household_invites hi
      where hi.household_id = target_household and hi.status = 'pending' and hi.expires_at > now())
  into occupied_count;

  return query select current_plan, base_count, extra_count, occupied_count,
    greatest(base_count + extra_count - occupied_count, 0);
end;
$$;

revoke all on function public.get_household_capacity(uuid) from public, anon;
grant execute on function public.get_household_capacity(uuid) to authenticated;
