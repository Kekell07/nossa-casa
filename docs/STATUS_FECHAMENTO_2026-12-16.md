# Nossa Casa | Fechamento técnico e pendências reais
Data: 16/12/2026
Repositório: https://github.com/Kekell07/nossa-casa
Commit de referência anterior: efd7fdf13f8967557c905d514834d52324f07190
Supabase: fdzxdkhzcyeigqqunnji, região São Paulo

## Concluído nesta etapa
- Revisão do repositório e do estado real do backend.
- Confirmado que tarefas, compras e agenda já usam Supabase, com RLS e sincronização por polling de 30 segundos.
- Confirmado que não há Edge Functions publicadas.
- Criados e aplicados índices para as FKs created_by das tabelas household_tasks, shopping_items e household_events.
- A consulta de verificação confirmou os três índices no banco.
- README atualizado para não descrever incorretamente os dados como locais.
- Nenhum segredo privado foi adicionado ao código, APK ou GitHub.

## Build Android já validado
- GitHub Actions run: 49887740464 (SUCCESS).
- Commit: 1f917004e9aec1dc87ec603ae35b951177550674.
- APK debug: SHA-256 21098f7241a0cb055848d1c154688489871e97aa9ee3952f7df0936328815995.
- Esse arquivo é para teste. Não é AAB de publicação nem release assinada.

## Estado de segurança observado
- RLS está ativo nas tabelas públicas verificadas.
- provider_events não tem política de cliente, intencionalmente, para impedir acesso direto a eventos de pagamento.
- Supabase Auth ainda reporta proteção contra senhas vazadas desativada. Ativar no painel Auth > Security and Protection.
- Foram encontrados índices ausentes em created_by nas três tabelas domésticas; já corrigidos e verificados.
- Há outras tabelas com prefixo rnl_ no mesmo projeto Supabase. Não foram alteradas, pois não fazem parte do escopo Nossa Casa.

## Bloqueios externos para lançamento
1. Testar cadastro, confirmação por e-mail, login e recuperação de senha em aparelho real.
2. Testar compartilhamento com duas contas e dois aparelhos.
3. Implementar convites/gestão de membros com autorização server-side.
4. Implementar despesas, orçamento e relatórios.
5. Decidir e implementar o trilho de cobrança permitido pela loja. Nenhum pagamento real está habilitado.
6. Integrar anúncios discretos apenas após criar/configurar conta e unidades de anúncio; premium sem anúncios.
7. Criar política de privacidade, exclusão de conta e suporte.
8. Configurar assinatura segura e gerar AAB de release.
9. Completar ficha da Play Store e testes de pré-lançamento.

## Regra de segurança para pagamentos
Não liberar premium por redirect, comprovante ou estado informado pelo app. O servidor precisa consultar o provedor oficial, validar produto/valor/estado e processar eventos com idempotência. Segredos ficam somente em Supabase Secrets.

## Próximo teste manual necessário
Instalar o APK debug e confirmar: (a) cadastro e recebimento do e-mail; (b) toque no link e retorno ao app; (c) login; (d) criação/edição/exclusão de tarefas, compras e agenda; (e) sincronização entre dois aparelhos. O build verde não substitui esse teste.
