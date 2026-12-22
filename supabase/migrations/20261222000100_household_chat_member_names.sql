-- Allow each authenticated household member to see only the display names
-- of other active members in their own household for the family chat.
drop policy if exists "household members can read household display names" on public.profiles;
create policy "household members can read household display names"
on public.profiles
for select
to authenticated
using (
  user_id = (select auth.uid())
  or exists (
    select 1
    from public.household_members viewer
    join public.household_members subject
      on subject.household_id = viewer.household_id
    where viewer.user_id = (select auth.uid())
      and viewer.status = 'active'
      and subject.user_id = profiles.user_id
      and subject.status = 'active'
  )
);

create or replace view public.household_chat_profiles
with (security_invoker = true)
as
select user_id, coalesce(nullif(trim(display_name), ''), 'Integrante') as display_name
from public.profiles;

revoke all on public.household_chat_profiles from public, anon;
grant select on public.household_chat_profiles to authenticated;
