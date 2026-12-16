# Segurança de pagamentos e identidade

- `supabase/bootstrap.sql`: estrutura inicial de residências, membros, produtos, tentativas, transações, direitos de acesso e eventos idempotentes, com RLS.
- `docs/PAGAMENTOS_E_SEGURANCA.md`: desenho dos fluxos Google Play, Apple, Pix/web, autenticação, reconciliação e testes.

**Importante:** ainda não existe projeto Supabase conectado. O SQL é uma base revisável, não foi aplicado nem testado em banco remoto. Nenhuma cobrança ou liberação premium está ativa.

## Supabase project
- Project: `nossa-casa`
- Project ref: `fdzxdkhzcyeigqqunnji`
- Region: `sa-east-1` (São Paulo)
- API URL: `https://fdzxdkhzcyeigqqunnji.supabase.co`
- Current status at setup: `ACTIVE_HEALTHY`
- Initial commerce schema and signup provisioning migrations were applied successfully.
- Eight public tables were verified with Row Level Security enabled.
- A database trigger provisions a free individual household for a new Auth identity. It never grants paid access.

## Not yet activated
- Email confirmation policy and production SMTP still need dashboard review/configuration.
- Google and Apple OAuth credentials and callback URLs are not configured.
- Google Play and Apple purchase products/API credentials/notifications are not configured.
- No payment verification Edge Function is deployed. Paid products must remain unavailable until store verification is implemented and sandbox-tested.
- The publishable client key is intentionally not committed here. Never put a Supabase secret/service-role key in the Android app or repository.


## Verified-email account gate
- New Auth identities receive a profile only; no household is created before email confirmation.
- The `public.ensure_personal_household()` RPC is a SECURITY INVOKER wrapper. It calls a private SECURITY DEFINER routine that checks `auth.uid()` and `auth.users.email_confirmed_at` before creating the first free household.
- Anonymous execution is revoked. Authenticated users may call the wrapper; it only provisions the caller's own household.
- The trigger function and privileged implementation live in the non-exposed `private` schema.
- Supabase Security Advisor confirms: 8/8 public tables have RLS; no public SECURITY DEFINER provisioning RPC remains; anonymous execution is denied.
- `provider_events` intentionally has RLS enabled and no client policies or grants. Only trusted server-side payment handlers should access it.

## Auth dashboard work still required
1. In Authentication > Providers, keep Email enabled and require email confirmations.
2. Configure a custom SMTP provider before production so confirmation, password reset, and change-email messages are deliverable and rate-limited.
3. Set the Site URL and redirect allowlist to the app's approved HTTPS landing/deep-link destinations.
4. Keep Google and Apple providers disabled until their OAuth credentials and redirect URIs are configured and tested.
5. Test sign-up, unverified sign-in denial, confirmation, password reset, email change, logout, and device/session restoration before release.

Do not paste SMTP passwords, OAuth client secrets, Google service-account keys, Apple private keys, or PSP credentials into chat or Git. Store them only in the provider dashboard or Supabase Edge Function secrets.
