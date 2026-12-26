# Notificações push do Nossa Casa

A estrutura de notificações já está criada no Supabase e no aplicativo. O envio real depende de conectar o projeto Android ao Firebase e configurar a credencial do servidor.

## O que já está implantado

- Tabelas privadas para preferências por usuário, tokens de dispositivos e histórico de notificações.
- Políticas RLS para que cada integrante só leia suas próprias notificações e gerencie seus próprios dispositivos/preferências.
- Gatilhos para novas tarefas, conclusão/reabertura de tarefas, novos compromissos, despesas e pagamentos, mensagens e itens de compras.
- Mensagens genéricas, sem valores financeiros ou conteúdo privado no texto da notificação.
- Edge Function `nossa-casa-register-device` para registrar tokens FCM após validar a sessão Supabase do usuário.
- Edge Function `nossa-casa-send-push` para enviar pelo FCM HTTP v1.
- O Android registra o token FCM após autenticação e mostra notificações recebidas em primeiro plano.
- O lembrete local diário das 19h permanece separado.

## 1. Criar o projeto Firebase

1. Acesse https://console.firebase.google.com/ e crie um projeto chamado **Nossa Casa**.
2. Adicione um aplicativo Android com o pacote exato `br.com.nossacasa`.
3. Baixe o arquivo `google-services.json`.
4. Coloque-o em `app/google-services.json` no projeto Android, sem alterar o nome.
5. No Google Cloud vinculado ao Firebase, confirme que a **Firebase Cloud Messaging API (V1)** está habilitada.

O Gradle já está preparado para aplicar o plugin Google Services quando esse arquivo existir. Sem o arquivo, a compilação pode continuar, mas o Firebase não gera tokens nem envia push.

## 2. Credencial do servidor FCM

1. No Firebase Console, abra Configurações do projeto > Contas de serviço.
2. Gere uma chave privada JSON para uma conta de serviço com permissão para enviar mensagens pelo Firebase Cloud Messaging.
3. No Supabase, abra Edge Functions > Secrets do projeto Nossa Casa.
4. Crie o segredo:
   - Nome: `FIREBASE_SERVICE_ACCOUNT_JSON`
   - Valor: conteúdo JSON completo da chave baixada.

**Nunca** coloque essa chave no Android, no GitHub ou em arquivos do repositório. Ela fica somente nos secrets do Supabase.

## 3. Criar o Database Webhook

No painel do Supabase do projeto Nossa Casa:

1. Abra Database > Webhooks.
2. Crie um webhook para a tabela `public.notifications`.
3. Evento: **INSERT**.
4. Destino: Edge Function `nossa-casa-send-push`.
5. Método: POST.
6. Cabeçalho de autorização: use a opção de autenticação com a chave service role do próprio projeto, no formato Bearer que o Supabase oferece.
7. Content-Type: `application/json`.

A função está implantada com verificação JWT habilitada. Não desative essa proteção.

## 4. Teste ponta a ponta

1. Instale uma versão do app compilada com o `google-services.json`.
2. Entre com uma conta que pertença a uma residência.
3. Aceite a permissão de notificações no Android.
4. Confirme que o token foi registrado em `public.device_push_tokens`.
5. Com outra conta integrante da mesma residência, crie uma tarefa.
6. Confirme que uma notificação foi criada em `public.notifications` para o outro integrante e enviada ao dispositivo.

## Tipos de aviso

- Tarefas: criação, conclusão e reabertura.
- Agenda: novo compromisso.
- Finanças: despesa registrada e pagamento atualizado.
- Mensagens: nova mensagem no espaço da família.
- Compras: item adicionado à lista.

As preferências ficam em `public.user_notification_preferences`, com opções independentes por categoria. Os valores padrão são ativados. A tela Configurações > Notificações já permite ativar ou desativar cada categoria. O token do aparelho também é removido da conta ao sair.
