# Nossa Casa Mark 2

Base de desenvolvimento: Build 413 (commit `1b88543165d9ac77a11a94dfe1b9f570d3c965fd`).

## Implementado nesta linha

- Planos Casal e Família com mensalidade e plano anual de 12 meses pelo valor de 10.
- Preços oficiais: Casal R$ 12,90/mês ou R$ 129,00/ano; Família R$ 19,90/mês ou R$ 199,00/ano; integrante adicional R$ 5,90/mês.
- Google Play Billing para consultar produtos únicos e assinaturas, escolher o plano básico e iniciar o fluxo de compra.
- Validação no servidor para assinaturas e suporte preservado para compras únicas antigas já verificadas.
- Preferências individuais de notificações em Configurações.
- Categorias independentes para tarefas, finanças, agenda, mensagens, compras, hábitos e atividades domésticas.
- Cadastro de token FCM no aparelho e apresentação de notificações Android.
- Gatilhos Supabase para criação/conclusão de hábitos e atividades domésticas.
- Correção do webhook de push: autenticação via Supabase Vault, sem chave de serviço embutida no gatilho.

## Pré-requisitos externos antes de liberar as compras e o push

- Criar e publicar os produtos e planos básicos na Play Console.
- Ativar as linhas correspondentes em `public.store_products` somente depois da configuração da Play Console.
- Configurar RTDN do Google Play Pub/Sub e as variáveis de audiência/conta de serviço.
- Adicionar `google-services.json` como segredo `GOOGLE_SERVICES_JSON` do GitHub Actions.
- Configurar `FIREBASE_SERVICE_ACCOUNT_JSON` nos segredos do Supabase.
- Testar o recebimento push em aparelho Android real, com o app aberto e em segundo plano.

A interface impede iniciar uma compra quando o produto não está ativo no catálogo do servidor ou não está disponível na Google Play.
