-- The app sells paid plans only through Google Play.
-- This also makes the retired PagBank create-pix endpoint reject these SKUs.
update public.store_products
set store = 'google_play'
where id in (
  'nossa_casa_casal_lifetime',
  'nossa_casa_familia_lifetime',
  'nossa_casa_seat_addon_lifetime'
)
and store = 'web_pix';
