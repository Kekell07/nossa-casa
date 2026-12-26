# Google Play RTDN setup

A Edge Function `nossa-casa-google-play-rtdn` já está implantada no Supabase e valida o JWT OIDC enviado pelo Pub/Sub antes de processar qualquer notificação.

## Endpoint

`https://fdzxdkhzcyeigqqunnji.supabase.co/functions/v1/nossa-casa-google-play-rtdn`

Configure o mesmo endereço como audiência (audience) do push autenticado do Pub/Sub.

## Secrets no Supabase

Em Supabase Dashboard → Project Settings → Edge Functions → Secrets, configure:

- `GOOGLE_PUBSUB_AUDIENCE`: exatamente o endpoint acima.
- `GOOGLE_PUBSUB_SERVICE_ACCOUNT_EMAIL`: e-mail da conta de serviço selecionada em Authentication do push subscription do Pub/Sub.
- `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`: JSON completo da conta de serviço autorizada na Google Play Developer API.
- `GOOGLE_PLAY_PACKAGE_NAME`: `br.com.nossacasa` (opcional; este é o padrão do código).

Nunca coloque o JSON da conta de serviço no aplicativo Android, no GitHub ou em mensagens.

## Google Cloud

1. Use um projeto Google Cloud e habilite Cloud Pub/Sub.
2. Crie um tópico, por exemplo `nossa-casa-play-rtdn`.
3. No tópico, conceda `Pub/Sub Publisher` à conta `google-play-developer-notifications@system.gserviceaccount.com`.
4. Crie uma assinatura do tipo Push apontando para o endpoint acima.
5. Habilite autenticação OIDC no push e selecione uma conta de serviço dedicada. Configure a audiência com o endpoint acima.
6. Conceda à service agent do Pub/Sub `roles/iam.serviceAccountTokenCreator` sobre a conta de serviço usada para assinar o JWT do push.
7. Copie o e-mail dessa conta de serviço para `GOOGLE_PUBSUB_SERVICE_ACCOUNT_EMAIL`.

## Google Play Console

1. Abra Monetizar → Configuração de monetização → Real-time developer notifications.
2. Habilite RTDN e informe `projects/SEU_PROJECT_ID/topics/nossa-casa-play-rtdn`.
3. Envie uma mensagem de teste e salve a configuração.
4. Habilite notificações de assinaturas e compras anuladas.

## Comportamento

- O endpoint exige JWT OIDC assinado pelo Google, audiência e e-mail esperados.
- O `messageId` do Pub/Sub é usado para idempotência.
- Cada evento relevante dispara `purchases.subscriptionsv2.get`; o payload RTDN não concede acesso sozinho.
- O token precisa estar associado a uma transação do usuário no banco. Se a notificação chegar antes da primeira validação do app, o endpoint retorna erro temporário para o Pub/Sub tentar novamente.
- A função suporta uma linha de assinatura por token. Compras com múltiplas linhas/add-ons precisam de uma extensão de modelo antes de serem habilitadas.
- O endpoint é implantado com a validação JWT padrão do Supabase desligada porque valida explicitamente o JWT OIDC do Pub/Sub no próprio código. Não remova essa validação interna.

## Dependências pendentes

O endpoint está implantado, mas não receberá eventos reais até os secrets acima, tópico, push subscription e RTDN estarem configurados. Também é necessário conceder à conta de serviço do Google Play acesso à Google Play Developer API para o app.
