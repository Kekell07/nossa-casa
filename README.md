# Nossa Casa 🏠

Aplicativo Android para organizar a rotina doméstica, compartilhar tarefas e manter listas e compromissos em um só lugar.

## Objetivo

Criar uma experiência simples, mobile-first e útil para pessoas que moram sozinhas, casais e famílias.

## Modelo comercial planejado

- **Individual:** gratuito, para uma pessoa.
- **Casal:** R$ 19,90, pagamento único, até 2 pessoas.
- **Família:** R$ 34,90, pagamento único, até 4 pessoas.
- **Integrante adicional:** R$ 4,90 por pessoa acima de 4, pagamento único.

Os preços são hipóteses iniciais e deverão ser validados antes do lançamento. Recursos pagos e vagas extras só poderão ser liberados após confirmação segura do pagamento no servidor. Não há mensalidade nem renovação automática no modelo planejado.

## Primeira etapa

- Aplicativo Android nativo com Jetpack Compose.
- Navegação inicial entre Início, Tarefas, Compras e Calendário.
- Base visual e estrutura de projeto.
- Pipeline de integração contínua para compilar APK de depuração.

## Estado do projeto

Em desenvolvimento. A primeira etapa funcional mantém tarefas, compras e agenda localmente. A autenticação Supabase está sendo integrada; sincronização compartilhada, convites, permissões e pagamentos continuam em desenvolvimento. O projeto ainda não está pronto para publicação ou cobrança.

## Privacidade e segurança

O aplicativo não deve coletar dados sem finalidade clara. Acesso compartilhado, convites, permissões e pagamentos deverão ser implementados no servidor antes de disponibilizar essas funções em produção.
