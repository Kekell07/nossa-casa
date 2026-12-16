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
