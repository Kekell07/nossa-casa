# Assinaturas da Google Play

O Nossa Casa usa assinaturas recorrentes para Casal, Família e integrantes adicionais. A validação acontece no servidor, consultando a Google Play Developer API. A chave privada da conta de serviço nunca deve ficar no APK nem no GitHub.

## Produtos e planos básicos

Crie os produtos de assinatura no app `br.com.nossacasa` com estes IDs exatos:

| Produto | ID do produto | Plano básico | Preço |
|---|---|---|---:|
| Casal | `nossacasa_casal` | `mensal` | R$ 12,90/mês |
| Casal | `nossacasa_casal` | `anual` | R$ 129,00/ano |
| Família | `nossacasa_familia` | `mensal` | R$ 19,90/mês |
| Família | `nossacasa_familia` | `anual` | R$ 199,00/ano |
| Integrante adicional | `nossacasa_integrante_adicional` | `mensal` | R$ 5,90/mês |

Os planos anuais concedem 12 meses de acesso pelo valor de 10 mensalidades. Não crie plano anual Individual.

O plano Individual é gratuito para uma pessoa e não precisa de produto na Google Play.

O complemento de histórico financeiro continua como compra única não consumível, ID `nossa_casa_finance_insights`, por R$ 9,90. Os antigos produtos vitalícios Casal/Família e o antigo adicional único ficam inativos para novas vendas; transações já verificadas e direitos existentes devem ser preservados.

## Ativar os produtos no banco

As linhas de catálogo já existem em `public.store_products`, com os valores oficiais atualizados. Elas permanecem com `active = false` até que os produtos e planos básicos sejam criados e publicados na Play Console.

Depois de confirmar os cinco planos básicos acima, ative somente estas linhas:

- `nc_casal_monthly`
- `nc_casal_yearly`
- `nc_familia_monthly`
- `nc_familia_yearly`
- `nc_extra_member_monthly`

Não ative os antigos produtos vitalícios.

## Conta de serviço para validação

1. No Google Cloud, crie uma conta de serviço.
2. Ative a Google Play Android Developer API.
3. Gere uma chave JSON e guarde-a em local seguro.
4. Na Play Console, convide o e-mail da conta de serviço em Usuários e permissões.
5. Conceda acesso de leitura aos dados de pedidos/assinaturas e permissão para reconhecer compras.
6. Restrinja o acesso ao aplicativo Nossa Casa sempre que possível.

Documentação oficial: https://developers.google.com/android-publisher/getting_started

## Segredos no Supabase

Em Project Settings → Edge Functions → Secrets, configure:

- `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`: conteúdo completo do JSON da conta de serviço.
- `GOOGLE_PLAY_PACKAGE_NAME`: `br.com.nossacasa`.

Não coloque o JSON no repositório, no aplicativo ou em mensagens.

## Notificações em tempo real de assinaturas (RTDN)

A função `nossa-casa-google-play-rtdn` já está implantada. Para que renovações, cancelamentos, períodos de carência e expirações atualizem o acesso automaticamente:

1. Crie um tópico Pub/Sub no Google Cloud.
2. Configure o tópico nas notificações em tempo real da Play Console.
3. Crie uma assinatura push para `https://fdzxdkhzcyeigqqunnji.supabase.co/functions/v1/nossa-casa-google-play-rtdn`.
4. Configure autenticação OIDC da assinatura push com uma conta de serviço.
5. No Supabase, configure `GOOGLE_PUBSUB_AUDIENCE` com a audiência exata do endpoint e `GOOGLE_PUBSUB_SERVICE_ACCOUNT_EMAIL` com o e-mail da conta de serviço OIDC.
6. Dê à conta de serviço permissão para publicar no tópico e à assinatura push permissão para invocar o endpoint.

## Fluxo de validação

A função `nossa-casa-verify-google-play`:

1. Exige uma sessão autenticada e confirma que o usuário é administrador da residência.
2. Consulta o token diretamente na Google Play Developer API.
3. Confere o produto e o plano básico (mensal/anual).
4. Confere o identificador ofuscado da conta.
5. Registra a transação e libera o direito de acesso no Supabase.
6. Reconhece a compra somente após a concessão do acesso.

A função também mantém suporte às compras únicas antigas já registradas, evitando perder direitos vitalícios existentes.

## Estado antes da publicação

O código do aplicativo e as funções do Supabase estão preparados. As compras reais só devem ser liberadas depois de criar/publicar os produtos na Play Console, configurar a conta de serviço e ativar as linhas correspondentes em `store_products`.