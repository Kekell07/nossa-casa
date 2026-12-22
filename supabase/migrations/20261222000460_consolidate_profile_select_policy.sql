-- The household display-name policy already includes the current user.
drop policy if exists "profile owner reads own profile" on public.profiles;
