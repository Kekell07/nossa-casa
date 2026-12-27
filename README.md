# Nossa Casa 🏠

Aplicativo Android nativo para organizar tarefas, compras e compromissos da residência, com autenticação e dados compartilhados pelo Supabase.

## Estado atual

- Android nativo com Jetpack Compose.
- Login, cadastro, confirmação por e-mail e recuperação de senha via Supabase Auth (PKCE).
- Deep link de autenticação: `nossacasa://auth-callback`.
- Tarefas, lista de compras e agenda gravadas no Supabase.
- Isolamento por residência com Row Level Security (RLS).
- Atualização automática dos dados a cada 30 segundos enquanto o app está aberto.
- Compatibilidade configurada para Android 16 / API 36.
- GitHub Actions executa testes unitários e gera APK de depuração.

## Modelo comercial planejado

- **Individual:** gratuito para 1 pessoa.
- **Casal:** R$ 12,90 por mês ou R$ 129,00 por ano, até 2 pessoas.
- **Família:** R$ 19,90 por mês ou R$ 199,00 por ano, até 4 pessoas.
- **Integrante adicional:** R$ 5,90 por mês por pessoa adicional; sem opção anual.
- Os planos anuais Casal e Família equivalem a 10 mensalidades, com desconto de 2 meses. Casal economiza R$ 25,80 e Família economiza R$ 39,80.
- As assinaturas mensal e anual são recorrentes e renovam no ciclo contratado até o cancelamento.

Os preços são a nova proposta comercial. A cobrança recorrente ainda precisa ser integrada e validada com Google Play Billing, incluindo produtos, renovação, cancelamento, período de acesso e notificações do servidor. O antigo checkout Pix de pagamento único foi removido da interface do app e não deve ser usado para vender os novos planos.

## O que já está implementado

- Navegação entre Início, Tarefas, Compras e Agenda.
- Cadastro e login com validação de e-mail e senha.
- Recuperação e atualização de senha.
- Tarefas com inclusão, conclusão e exclusão.
- Lista de compras com inclusão e exclusão.
- Agenda com inclusão e exclusão de compromissos.
- Sincronização de dados por PostgREST com recarga periódica.
- Tabelas compartilhadas protegidas por RLS.

## O que impede o lançamento comercial

1. Teste manual de cadastro, confirmação de e-mail e recuperação em aparelho Android real.
2. Teste com duas contas e dois aparelhos para comprovar compartilhamento entre membros.
3. Convites e gestão de membros ainda não implementados.
4. Despesas, orçamento e relatórios ainda não implementados.
5. Pagamentos, validação server-side e reembolsos ainda não implementados.
6. Anúncios ainda não integrados.
7. Proteção contra senhas vazadas deve ser ativada nas configurações do Supabase Auth.
8. Política de privacidade, exclusão de conta, suporte e ficha da loja ainda precisam ser concluídos.
9. É necessário gerar AAB de release com chave de assinatura protegida. O APK atual é apenas de depuração.

## Segurança

- A chave publishable do Supabase pode estar no cliente; nunca colocar `service_role`, segredo PagBank ou credenciais privadas no APK ou no GitHub.
- O cliente nunca deve decidir se uma compra foi paga.
- Acesso premium só pode ser liberado após confirmação oficial no servidor.
- Para venda de recursos digitais dentro da Google Play, seguir Google Play Billing ou programa alternativo formalmente permitido e integrado.
- Não habilitar PIX externo dentro do app da Play Store sem confirmar elegibilidade e cumprir os requisitos do programa aplicável.

## Backend

Projeto Supabase: `fdzxdkhzcyeigqqunnji` (região São Paulo).

Tabelas de dados domésticos: `households`, `household_members`, `household_tasks`, `shopping_items` e `household_events`. As tabelas expostas relevantes têm RLS habilitado. `provider_events` permanece sem políticas de cliente intencionalmente.

Migrações e instruções estão em `supabase/`. O arquivo `BACKUP_CONTINUIDADE_2026-12-16.md` registra o histórico técnico e os artefatos de build.
