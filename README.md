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

- **Individual:** gratuito.
- **Casal:** R$ 19,90, pagamento único, até 2 pessoas.
- **Família:** R$ 34,90, pagamento único, até 4 pessoas.
- **Integrante adicional:** R$ 4,90, pagamento único por pessoa adicional.
- Acesso vitalício, sem mensalidade ou renovação automática.

Esses produtos ainda não estão à venda. Não existe checkout funcional nem concessão de acesso após pagamento.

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
