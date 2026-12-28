# Central Administrativa Nossa Casa

## Base preservada
- Mark 1: `Mark-20261227-24.8MB` (Build #595, commit `13c77528b7f73ecef474b52a235fb8cf33da7c24`).
- A implementação continua isolada na branch `feature/admin-from-mark1-20261227` e no PR #12.
- O site público Floot não faz parte deste trabalho.
- A conta OWNER permanece vinculada ao usuário Auth existente `venarkjr37@gmail.com`; o e-mail administrativo não foi alterado.

## Arquitetura
- Android nativo: Kotlin e Jetpack Compose.
- Supabase: Auth, PostgreSQL e Edge Functions.
- GitHub: código-fonte, revisão e build de APK.
- Google Play: fonte oficial de estado das assinaturas e relatórios financeiros da loja.
- Nenhuma chave secreta/service role deve ser incluída no APK.

## Funções administrativas
Papéis previstos:
- `owner`: controle total, incluindo gestão da equipe administrativa.
- `admin`: operação geral, sem poder alterar a equipe OWNER.
- `finance`: assinaturas, financeiro e custos.
- `support`: usuários e assinaturas para atendimento.
- `viewer`: leitura dos módulos autorizados.

A autorização é validada no servidor após validação do JWT. A função `get_platform_admin_role` consulta a tabela privada. A alteração de papéis passa por RPCs privadas para o cliente e executáveis somente por `service_role`. O OWNER não pode ser desativado nem substituído pela tela de gestão.

## Navegação implementada no Android
A navegação contempla:
1. Visão geral
2. Usuários
3. Assinaturas
4. Financeiro
5. Planos e preços
6. Estatísticas
7. Notificações
8. Suporte
9. Saúde do sistema
10. Custos
11. Auditoria e segurança
12. Configurações
13. Acessos administrativos (OWNER)

A visão geral foi simplificada para quatro cards: usuários cadastrados, assinaturas ativas, novos usuários no mês e assinaturas que exigem atenção (carência + espera). Indicadores de canceladas, expiradas e residências permanecem nos módulos de detalhe, sem poluir a tela inicial. A receita líquida só aparece na visão geral quando houver valor efetivamente conciliado. A gestão de papéis possui tela e ações de backend para atribuir `admin`, `finance`, `support` e `viewer` a contas que já existam no Auth.

Os módulos Planos, Estatísticas, Notificações, Suporte, Saúde do sistema e Configurações estão apresentados na navegação, mas ainda exigem implementação de seus fluxos de dados e ações. A interface identifica esses módulos como preparados, sem simular dados ou operações inexistentes.

## Financeiro e conciliação
O banco atual guarda transações verificadas e catálogo de produtos, mas não é suficiente para afirmar receita recebida, taxa real da loja, reembolsos, impostos ou repasses. O painel mantém esses valores como não conciliados até importar/conectar os relatórios oficiais da Google Play. O preço de catálogo nunca é tratado como receita realizada. Custos operacionais manuais podem ser cadastrados e editados.

## Exportações
PDF e Excel permanecem no escopo de entrega. Ainda não estão implementados nesta etapa do código. A geração de planilhas deve produzir arquivo XLSX verdadeiro, não apenas renomear CSV.

## Implantação e validação
- Migration `admin_roles_matrix` aplicada no projeto Supabase `fdzxdkhzcyeigqqunnji` pela conexão Supabase.
- Edge Function `nossa-casa-admin-manage` publicada na versão 6 e `nossa-casa-admin-overview` na versão 3, ambas com JWT obrigatório.
- Migration `admin_user_access_actions` aplicada; RPC de auditoria de suspensão/reativação executável apenas por `service_role` (verificação confirmou sem EXECUTE para `anon` e `authenticated`).
- Verificação SQL confirmou OWNER ativo, um administrador ativo, sem EXECUTE para `anon`/`authenticated` nas RPCs de gestão, e EXECUTE restrito a `service_role`.
- Build Android e testes automatizados devem passar antes de disponibilizar APK.
- Build #662 concluiu com sucesso. Build #665 inclui a primeira rodada de gestão real de usuários e segue em validação; não distribuir APK antes de confirmar o resultado.
- Testes manuais de OWNER, ADMIN, FINANCE, SUPPORT, VIEWER e usuário comum são obrigatórios.
- Não mesclar PR nem substituir a Mark 1 antes da validação funcional, segurança, integração financeira e exportações.
