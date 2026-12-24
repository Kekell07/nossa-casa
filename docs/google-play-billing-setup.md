# Configuração de compras pela Google Play

O aplicativo usa compras únicas (INAPP). A confirmação da compra é feita no servidor, consultando a Google Play Developer API. A chave privada da conta de serviço nunca deve ficar no APK nem no GitHub.

## Produtos na Play Console

Crie os quatro produtos no app, usando estes IDs exatamente:

| Produto | ID | Tipo no sistema | Preço inicial |
|---|---|---|---:|
| Casal | `nossa_casa_casal_lifetime` | Não consumível | R$ 19,90 |
| Família | `nossa_casa_familia_lifetime` | Não consumível | R$ 34,90 |
| Integrante adicional | `nossa_casa_seat_addon_lifetime` | Consumível | R$ 4,90 |
| Histórico financeiro (plano Gratuito) | `nossa_casa_finance_insights` | Não consumível | R$ 9,90 |

O adicional é consumível na Google Play para permitir novas compras do mesmo produto. O histórico financeiro é uma compra única não consumível, exclusiva do plano Gratuito. Casal e Família já incluem gráficos e histórico coletivo automaticamente. O direito de acesso gerado por cada compra fica registrado permanentemente no banco de dados.

## Conta de serviço para validar compras

1. No Google Cloud, crie uma conta de serviço.
2. Ative a **Google Play Android Developer API** no projeto.
3. Gere uma chave JSON para a conta de serviço e guarde o arquivo em local seguro.
4. Na Play Console, abra **Usuários e permissões** e convide o e-mail da conta de serviço.
5. Conceda as permissões necessárias para compras: **Ver dados financeiros, pedidos e respostas de cancelamento** e **Gerenciar pedidos e assinaturas**.
6. Restrinja o acesso ao aplicativo Nossa Casa sempre que a Play Console permitir.

A documentação oficial descreve a criação da conta e as permissões em:
https://developers.google.com/android-publisher/getting_started

## Segredos no Supabase

No projeto Supabase, abra **Project Settings → Edge Functions → Secrets** e adicione:

- `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`: conteúdo completo do arquivo JSON da conta de serviço, em uma única variável secreta.
- `GOOGLE_PLAY_PACKAGE_NAME`: `br.com.nossacasa`.

Não coloque o conteúdo JSON no repositório, no aplicativo ou em mensagens. Os segredos de acesso ao Supabase são fornecidos pelo ambiente das Edge Functions.

## Validação

A função `nossa-casa-verify-google-play`:

1. Exige uma sessão autenticada do Nossa Casa.
2. Consulta o produto e o token diretamente na Google Play Developer API.
3. Exige estado de compra concluída e vincula a compra ao ID da conta Nossa Casa por identificador ofuscado.
4. Registra o token uma única vez e concede o plano ou a vaga adicional no Supabase.
5. Confirma a compra não consumível ou consome o adicional somente depois de liberar o direito no banco.

A conta de serviço e os produtos da Play Console ainda precisam ser configurados antes de uma compra real ou de teste ser validada.
