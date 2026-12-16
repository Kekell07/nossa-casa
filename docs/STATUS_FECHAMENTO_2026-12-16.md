# Nossa Casa | Status técnico atualizado
Data: 16/12/2026
Repositório: https://github.com/Kekell07/nossa-casa
Commit atual: c9c9cd88d481e24427385b1486e1f7063e26c19f
Supabase: fdzxdkhzcyeigqqunnji, região São Paulo

## Funcionalidades implementadas no código e banco
- Cadastro, confirmação por e-mail, login, recuperação e atualização de senha via Supabase Auth com PKCE.
- Sessão autenticada restaurada pelo SDK do Supabase ao reabrir o app; não armazenar senha localmente.
- Desbloqueio biométrico opcional no aparelho, com fallback para e-mail/senha.
- Espaço pessoal da residência e dados compartilhados com RLS.
- Tarefas, lista de compras e agenda.
- Despesas domésticas, estado pago/pendente, categorias e orçamentos mensais.
- Hábitos domésticos com frequência e conclusão diária sincronizada.
- Atualização periódica dos dados enquanto o app está aberto.
- Testes unitários de lógica e build Android automatizado.

## Verificações realizadas nesta etapa
- GitHub Actions run 49908965485: SUCCESS.
- Commit: c9c9cd88d481e24427385b1486e1f7063e26c19f.
- Artifact: 17048698436 (nossa-casa-debug-apk).
- APK extraído e verificado em /mnt/data/nossa-casa-dec16/app-debug.apk.
- SHA-256 do APK: c1aa1728bff6d7460912f29c75b474ddfb28b644b807b8fcd8e7f782bb2cc9a7.
- Consulta read-only no Supabase confirmou household_expenses, household_budgets, household_habits e household_habit_completions existentes.
- Nenhum segredo privado foi adicionado ao APK ou repositório.

## Ainda pendente
1. Convites de membros, associação de contas e gestão de permissões.
2. Edição/exclusão completa de hábitos e gerenciamento avançado de orçamentos.
3. Documentos e armazenamento privado por residência.
4. Lembretes/notificações locais e painel Meu Dia ampliado.
5. Relatórios financeiros mais completos.
6. Pagamentos e desbloqueio Premium. Produtos no banco não significam checkout ativo.
7. Anúncios discretos no plano gratuito e remoção de anúncios no Premium.
8. Política de privacidade, exclusão de conta e canal de suporte.
9. Teste real em dois aparelhos/contas e fluxos de recuperação.
10. Assinatura de release, AAB, ficha e validações da Google Play.

## Segurança e publicação
- A biometria é uma camada local de desbloqueio; a autenticação continua baseada na sessão do Supabase.
- A sessão é persistida pelo SDK; a senha não deve ser salva em preferências.
- O APK disponível é debug/teste, não uma versão assinada para publicação.
- Antes de ativar pagamentos, validar as regras atuais da Google Play para cobrança de recursos digitais.
- PagBank e outros segredos devem ficar somente em Supabase Secrets.
- Supabase Auth ainda precisa ter proteção contra senhas vazadas ativada no painel (Auth > Security and Protection).

## Próximos testes manuais
- Reabrir o app após login e confirmar restauração automática da sessão.
- Ativar biometria nas configurações do app, fechar e reabrir, validar digital/rosto e fallback de senha.
- Testar despesas, orçamento e hábitos com conexão real.
- Testar sincronização com duas contas e dois aparelhos.
