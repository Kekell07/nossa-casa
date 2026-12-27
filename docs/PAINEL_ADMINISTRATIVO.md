# Painel Administrativo Nossa Casa

## Base de desenvolvimento
- Mark 1: `Mark-20261227-24.8MB` (Build #595, commit `13c77528b7f73ecef474b52e2da6802266854a72`).
- Esta implementação administrativa parte diretamente da Mark 1; não incorpora o histórico divergente da branch administrativa anterior.

## Arquitetura
- Android nativo: experiência comum e Central Administrativa para contas autorizadas.
- GitHub: código-fonte, revisão por PR e automação de build do APK.
- Supabase: autenticação, autorização, banco e Edge Functions.
- Google Play: fonte oficial dos eventos e do estado das assinaturas.
- Site Floot público: vitrine institucional independente, sem participação nesta implementação.

## Acesso e navegação
A conta administrativa principal está vinculada ao usuário Auth de e-mail `venarkjr37@gmail.com`, com papel `owner` ativo em `private.platform_admins`. O aplicativo valida o papel no servidor após a autenticação. O OWNER pode alternar entre a Central Administrativa e a experiência comum do Nossa Casa sem encerrar a sessão.

## Segurança
A autorização usa `private.platform_admins`, separada de `household_members`. Ser administrador de uma residência não concede acesso administrativo ao produto. As Edge Functions exigem JWT válido, resolvem o usuário com Auth e verificam o papel usando a chave server-side. Nenhuma chave service_role ou credencial Google Play pode ser incluída no APK, no navegador ou no repositório.

As tabelas administrativas ficam no schema privado. RPCs de leitura/gravação de custos e auditoria são executáveis somente por `service_role`; o cliente Android chama apenas as Edge Functions protegidas.

## Módulos Android e API
- Visão geral: contagens agregadas de usuários, residências e estados de assinatura.
- Usuários: lista paginada de contas, e-mail, data de cadastro, último acesso, bloqueio Auth e residências.
- Assinaturas: lista paginada de transações, produto, loja, estado reportado e validade.
- Custos: consulta, cadastro e edição de lançamentos operacionais.
- Auditoria: consulta dos eventos administrativos.
- Alternância para o aplicativo normal sem novo login.

## Limites financeiros
O banco atual registra transações verificadas e catálogo de produtos, mas não guarda um valor financeiro conciliado por renovação nem os repasses/taxas efetivos da Google Play. Por isso, o dashboard não apresenta faturamento líquido estimado como se fosse receita recebida. Receita bruta, taxas, reembolsos, impostos e repasses precisam ser conciliados com os relatórios oficiais da loja. Custos operacionais podem ser registrados separadamente.

## Implantação e validação
- A fundação de autorização, o OWNER e a Edge Function de visão geral estão ativos.
- A Edge Function `nossa-casa-admin-manage` valida JWT e papel administrativo e fornece os módulos de consulta/gestão.
- As RPCs administrativas de custos e auditoria estão restritas a service_role.
- A implementação derivada da Mark 1 deve permanecer em PR de rascunho até o build final, testes ponta a ponta com OWNER e usuário comum e revisão das limitações de conciliação financeira.
