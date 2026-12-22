-- Do not expose the invite_code column to other household members through profiles.
drop policy if exists "household members can read household display names" on public.profiles;

-- The view runs with its owner privileges but returns only names for the caller's
-- own active household(s), never invite codes or other profile columns.
create or replace view public.household_chat_profiles
with (security_invoker = false, security_barrier = true)
as
select p.user_id, coalesce(nullif(trim(p.display_name), ''), 'Integrante') as display_name
from public.profiles p
where p.user_id = auth.uid()
   or exists (
      select 1
      from public.household_members viewer
      join public.household_members subject on subject.household_id = viewer.household_id
      where viewer.user_id = auth.uid()
        and viewer.status = 'active'
        and subject.user_id = p.user_id
        and subject.status = 'active'
   );

revoke all on public.household_chat_profiles from public, anon;
grant select on public.household_chat_profiles to authenticated;
