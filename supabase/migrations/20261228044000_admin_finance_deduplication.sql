-- Prevent the same Google Play earning line from being counted twice across repeated imports.
alter table public.admin_financial_entries
  drop constraint if exists admin_financial_entries_import_id_row_hash_key;
create unique index if not exists admin_financial_entries_row_hash_uidx
  on public.admin_financial_entries(row_hash);