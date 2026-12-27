# Painel Administrativo Nossa Casa

## Arquitetura
- Android nativo: modo comum para usuários; central móvel para administradores autorizados.
- Painel web administrativo: aplicação separada, acessível por navegador.
- Site Floot público: permanece como vitrine institucional.
- Supabase: autenticação, autorização, banco e funções server-side.
- Google Play: fonte oficial de eventos e estado das assinaturas.

## Segurança
A autorização do produto usa `private.platform_admins`, separada de `household_members`. Ser administrador de uma residência não concede acesso administrativo ao produto. A tabela não concede acesso ao cliente; a função `public.is_platform_admin(uuid)` só pode ser executada por `service_role`. As Edge Functions devem validar o JWT do usuário antes de verificar o papel.

## Fundação criada
- `private.platform_admins`: papéis owner/admin/finance/support.
- `private.platform_admin_audit_log`: trilha de auditoria.
- `private.admin_cost_entries`: custos operacionais manuais/importados.
- `nossa-casa-admin-overview`: endpoint de leitura agregada para o dashboard.

## Configuração ainda necessária
O administrador principal ainda precisa ser vinculado ao UUID correto da conta Auth. Não inserir um e-mail ou UUID presumido. Até essa vinculação, o endpoint deve negar acesso administrativo.

## Dados financeiros
O endpoint inicial retorna contagens de usuários, residências e status de assinaturas. Não calcula faturamento como lucro. Receita, comissão, reembolsos, impostos e custos devem ser conciliados com relatórios oficiais da loja e lançamentos de custo.

## Deploy
Deploy da função requer projeto Supabase ativo e variáveis server-side configuradas. Não colocar service role ou credenciais da Google Play no Android, browser ou GitHub.