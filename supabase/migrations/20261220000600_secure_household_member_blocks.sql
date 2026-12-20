create index if not exists household_member_blocks_user_id_idx
  on public.household_member_blocks(user_id);
create index if not exists household_member_blocks_blocked_by_idx
  on public.household_member_blocks(blocked_by);
drop policy if exists household_member_blocks_client_deny on public.household_member_blocks;
create policy household_member_blocks_client_deny
  on public.household_member_blocks
  for all to authenticated
  using (false)
  with check (false);