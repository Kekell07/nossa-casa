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


## Identidade visual e autenticação por e-mail

- A marca do aplicativo usa um símbolo vetorial próprio em `app/src/main/res/drawable/ic_nossa_casa.xml`, sem depender de arquivo de imagem externo.
- O mesmo símbolo aparece no ícone do Android, na tela de acesso e no cabeçalho.
- Modelos de e-mail em português: `supabase/templates/confirmation.html` e `supabase/templates/recovery.html`. Para aplicá-los no projeto hospedado, copie o conteúdo para Authentication > Email Templates > Confirm signup e Reset Password no painel Supabase.

### Redirecionamento do aplicativo

O aplicativo envia `nossacasa://auth-callback` como URL de retorno após confirmação e recuperação. No Supabase, em Authentication > URL Configuration, adicione exatamente `nossacasa://auth-callback` em Redirect URLs. O template de confirmação deve manter o link `{{ .ConfirmationURL }}`. Se a URL não estiver na lista permitida, o Supabase pode usar o Site URL configurado, que em projetos de desenvolvimento costuma ser localhost, causando ERR_CONNECTION_REFUSED.
