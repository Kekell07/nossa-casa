# Firebase Cloud Messaging (push) do Nossa Casa

O backend Supabase já possui as funções `nossa-casa-register-device` e `nossa-casa-send-push`, a tabela `device_push_tokens`, a tabela `notifications` e o gatilho que envia cada notificação ao Firebase Cloud Messaging.

## Configuração necessária no Firebase

1. Abra o projeto Firebase usado pelo Nossa Casa.
2. Registre um aplicativo Android com o pacote exato `br.com.nossacasa`.
3. Baixe o arquivo `google-services.json`.
4. Disponibilize esse arquivo como segredo `GOOGLE_SERVICES_JSON` do GitHub Actions ou coloque-o localmente em `app/google-services.json` para compilar.
5. Ative a Firebase Cloud Messaging API no projeto Google Cloud vinculado ao Firebase.
6. Gere/identifique a conta de serviço que envia mensagens FCM e mantenha sua chave JSON protegida.

O Gradle só aplica o plugin Google Services quando o arquivo de configuração está presente. Sem esse arquivo, o APK compila, mas não consegue gerar nem registrar tokens FCM.

## Segredo no Supabase

Em Project Settings → Edge Functions → Secrets, configure:

- `FIREBASE_SERVICE_ACCOUNT_JSON`: JSON completo da conta de serviço autorizada a enviar mensagens FCM.

A conta precisa ter permissão para enviar mensagens ao projeto Firebase correto. Nunca inclua esse JSON no APK ou no repositório.

## Como funciona no aplicativo

- O Android solicita a permissão de notificações quando a pessoa ativa o recurso em Configurações.
- O Firebase gera um token do dispositivo.
- O aplicativo envia o token autenticado para `nossa-casa-register-device`.
- O token é armazenado em `device_push_tokens` e associado à conta.
- Cada registro na tabela `notifications` aciona o envio push pelo Supabase.
- O canal Android usado é `nossa_casa_updates`.

## Categorias configuradas

- Tarefas
- Finanças
- Agenda
- Mensagens
- Compras
- Hábitos
- Atividades domésticas

As preferências individuais ficam em `user_notification_preferences`. Hábitos e atividades domésticas já possuem categorias próprias e os gatilhos de banco correspondentes.

## Segurança do webhook

O gatilho PostgreSQL usa os segredos `project_url` e `secret_key` armazenados no Supabase Vault. Não copie chaves de serviço para arquivos de migração nem para o repositório.

## Teste de ponta a ponta

Depois de adicionar o arquivo Firebase ao build e configurar `FIREBASE_SERVICE_ACCOUNT_JSON`:

1. Instale o APK em um aparelho Android com Google Play Services.
2. Entre na conta Nossa Casa e permita notificações.
3. Confirme que o token aparece como ativo em `device_push_tokens`.
4. Gere uma notificação de teste pelo próprio aplicativo.
5. Confirme o recebimento com o app aberto e em segundo plano.
6. Verifique `notifications.push_sent_at` e os logs da função `nossa-casa-send-push`.

Não considere push em segundo plano validado até concluir esse teste em um aparelho real.

## Registro automático e retentativa

O aplicativo registra/atualiza o token FCM sempre que uma sessão autenticada é aberta, desde que a permissão Android esteja concedida. Quando o token muda, a próxima inicialização sincroniza o token atualizado.

Notificações sem um dispositivo ativo não são marcadas como enviadas. Ao registrar um aparelho, notificações pendentes das últimas 48 horas são reenviadas. Uma rotina do banco também tenta novamente, a cada 5 minutos, envios pendentes para contas com token ativo. O campo `push_sent_at` só é preenchido quando o Firebase aceita o envio para todos os aparelhos ativos daquela conta.

O payload contém `notification` e prioridade Android alta: com o app em segundo plano, o Android exibe a notificação pelo sistema; com o app aberto, `NossaCasaMessagingService` a exibe.

## Fuso horário

Os horários do chat são convertidos de UTC para `America/Sao_Paulo` antes de serem exibidos. Os lembretes da agenda também são programados usando o fuso de Brasília, independentemente do fuso configurado no aparelho.
