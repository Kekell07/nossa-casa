# Central Administrativa Nossa Casa

## Preservação e limites do projeto
- Mark 1 oficial preservada: `Mark-20261227-24.8MB`, Build #595.
- Desenvolvimento isolado na branch `feature/admin-from-mark1-20261227`, PR #12 ainda não mesclado.
- O site público Floot não faz parte desta implementação.
- OWNER continua associado à conta Auth existente `venarkjr37@gmail.com`; o e-mail não foi alterado.
- Nenhuma chave service_role ou segredo de provedor é incluído no APK.
- Não mesclar PR, publicar ou substituir a Mark 1 sem autorização expressa.

## Arquitetura
- Android nativo: Kotlin + Jetpack Compose.
- Backend: Supabase Auth, PostgreSQL e Edge Functions.
- Push: Firebase Cloud Messaging por meio do fluxo de notificações existente.
- Fonte de assinaturas: Google Play / transações verificadas.
- Financeiro: importação manual do Relatório de ganhos oficial do Google Play (ZIP/CSV).

## Perfis e segurança
- `owner`: controle total e gestão de perfis administrativos.
- `admin`: operação geral, sem alterar o OWNER.
- `finance`: financeiro, custos e dados financeiros autorizados.
- `support`: atendimento e gestão de chamados.
- `viewer`: leitura dos módulos permitidos.
- JWT é validado nas Edge Functions administrativas.
- As tabelas administrativas novas têm RLS habilitado, sem grants de leitura/escrita para `anon` ou `authenticated`; o acesso operacional é exclusivo do `service_role`.
- O Advisor ainda sinaliza 9 RPCs `SECURITY DEFINER` já existentes no produto. Foram revisadas: todas usam `search_path` vazio, não aceitam execução por `anon` e validam `auth.uid()` ou o papel de administrador da residência. O aviso permanece porque usuários autenticados precisam executar essas operações.
- O Advisor também informa que a proteção de senha vazada do Supabase Auth está desativada. O recurso é disponível no Pro ou superior; no Free, usar como compensação senha mínima de 8 caracteres e requisitos de composição mais fortes. Antes da publicação, confirmar o plano e ajustar Authentication > Sign In / Providers > Email.
- Atribuição de responsável em chamado valida se o destino é um administrador.
- Suspender um usuário comum bloqueia o acesso por 7 dias, mas não cancela nem altera sua assinatura.
- Contas administrativas, inclusive inativas, não podem ser suspensas pelo fluxo de usuário comum.

## Organização operacional em 7 áreas
A navegação da Central foi reorganizada para apresentar sete áreas de trabalho, mantendo os módulos existentes por trás:
1. Início: resumo operacional.
2. Clientes: consulta e gestão de usuários.
3. Assinaturas: assinaturas e catálogo de planos/preços.
4. Financeiro: relatórios financeiros e despesas.
5. Atendimento: chamados e respostas.
6. Comunicação: campanhas e notificações.
7. Gestão: desempenho, alertas técnicos, histórico, equipe/permissões e ajustes.

A navegação respeita os perfis já existentes. FINANCE vê financeiro e assinaturas; SUPPORT vê clientes, assinaturas e atendimento; VIEWER não recebe acesso a ajustes nem gestão de equipe; somente OWNER administra permissões. Os nomes e agrupamentos simplificam o uso, mas não ampliam privilégios do backend.

## Módulos e situação funcional

### Visão geral
- Cards enxutos para usuários, assinaturas ativas, novos usuários e assinaturas que exigem atenção.
- Detalhes e históricos permanecem nos módulos próprios.

### Usuários e assinaturas
- Listagem paginada, 50 registros por página.
- Busca local na página carregada por nome/e-mail ou dados de assinatura/pedido.
- Filtro de situação nas assinaturas.
- Histórico de transações e tentativas de pagamento.
- Suspensão de 7 dias e reativação de usuários comuns com confirmação e auditoria.
- Não há cancelamento administrativo direto de assinatura Google Play: isso depende da integração autorizada com Google Play Developer API e credenciais de serviço. Não é simulado no banco.

### Financeiro
- Importa ZIP/CSV do Relatório de ganhos do Google Play, incluindo UTF-16, e exige a coluna Package ID para evitar importar outro aplicativo.
- Lê linhas de cobranças, taxas Google, impostos, reembolsos e ajustes; filtra o pacote `br.com.nossacasa`.
- Preserva moeda e linha original para auditoria.
- Deduplicação global por hash evita somar novamente as mesmas linhas ao reimportar um relatório.
- Cards exibem bruto, taxas, impostos, reembolsos, líquido do relatório, custos do período e resultado após custos.
- Custos mensais/anuais são rateados pelo período importado; custos pontuais entram quando a data está dentro do período.
- Os cards de resumo somam BRL. Outras moedas permanecem armazenadas, mas não são convertidas para BRL.
- O líquido do relatório não é prova de depósito bancário. A conciliação final exige comparar com o extrato/relatório de repasse.
- Preço de catálogo nunca é tratado como receita realizada.
- A importação é manual pelo arquivo exportado do Play Console; integração automática com Google Cloud Storage/Play Developer API ainda depende de credenciais e configuração do proprietário.

### Exportações
- PDF gerado com Android PdfDocument.
- XLSX verdadeiro gerado em OOXML, não CSV renomeado.
- Exportação disponível nos módulos administrativos com dados carregados.

### Estatísticas
- Eventos registrados: abertura do app, cadastro de perfil, criação de residência e compra verificada.
- DAU, WAU, MAU, novos usuários, compradores, conversão e retenção D7 são calculados a partir dos eventos disponíveis.
- O histórico começa a ser coletado a partir da implantação. Não há retroalimentação artificial de atividade anterior.
- Retenção D7 só aparece quando houver coorte suficiente.

### Notificações
- Campanhas para todos, assinantes ativos, usuários recentes, usuários inativos ou apenas administradores (público seguro para testes).
- Rascunho, agendamento, envio imediato e cancelamento antes do processamento.
- Agendador PostgreSQL executa a fila a cada minuto.
- Cada destinatário recebe notificação interna e o gatilho existente encaminha push ao FCM.
- Entrega confirmada só é marcada quando o FCM confirma o envio; ausência de dispositivo permanece pendente.
- Falhas de entrega são registradas para o módulo Saúde do sistema.

### Suporte
- Usuário abre e acompanha chamados na área de Configurações do aplicativo.
- Limites antiabuso: até 5 chamados por dia e 20 respostas por hora por usuário.
- Administração visualiza e responde, altera status e prioridade.
- Respostas administrativas geram notificação ao usuário.

### Saúde do sistema
- Verifica acesso ao banco, quantidade de usuários, dispositivos push ativos, notificações sem confirmação recente e lotes financeiros.
- Exibe ocorrências recentes registradas de falhas do push e da API administrativa.
- Ainda não integra Crashlytics, logs completos do Supabase, métricas de latência nem relatório de falhas por versão do APK.

### Configurações
- Armazena parâmetros JSON administrativos no servidor.
- Somente OWNER altera; demais perfis autorizados podem consultar.
- Chaves com nomes de segredo/token/senha/API key são bloqueadas e esses campos não devem ser guardados nessa tabela.
- Os parâmetros ainda não são consumidos como feature flags pelo aplicativo. A ligação de cada configuração ao comportamento do app é uma etapa separada.

### Auditoria, custos e acesso administrativo
- Auditoria de gestão de papéis e suspensão/reativação permanece ativa.
- Custos operacionais continuam no módulo próprio.
- OWNER pode gerir os papéis `admin`, `finance`, `support` e `viewer`.

## Supabase: migrations e funções publicadas
Migrations administrativas aplicadas:
- `admin_roles_matrix`
- `admin_user_access_actions`
- `admin_harden_user_access_actions`
- `admin_operations_suite`
- `admin_event_capture`
- `admin_finance_deduplication`
- `admin_system_events`
- `admin_operations_audit`
- `admin_notification_cron_fix`
- `admin_notification_admin_test_audience`

Edge Functions ativas verificadas:
- `nossa-casa-admin-manage` v11 (JWT obrigatório)
- `nossa-casa-admin-overview` v3 (JWT obrigatório)
- `nossa-casa-admin-operations` v9 (JWT obrigatório)
- `nossa-casa-track-event` v1 (JWT obrigatório)
- `nossa-casa-support` v2 (JWT obrigatório)
- `nossa-casa-send-push` v5 (webhook interno; JWT desativado conforme fluxo existente)

## Validação e pendências de entrega
- O build #674 foi concluído com sucesso para a primeira versão administrativa, mas antecede os novos módulos.
- Builds intermediários mais recentes encontraram erros de compilação em argumentos Compose; correções foram aplicadas.
- Build #711, #724 e #732 passaram nos testes e na geração do APK. Build #732 também aprovou os testes automatizados do importador (CSV, ZIP, UTF-16 e XLSX) e as correções de validação do Package ID. SHA-256 do APK #732: `239cdea704a26b46f6bd301bdc847446bd4ab627cdb0501ac7d8ddb0e4710abc`. Só distribuir APK após testes e upload do artefato mais recente.
- O APK #732 é debug e o workflow ainda usa a assinatura debug padrão do runner. Como o runner muda entre builds, a assinatura pode diferir da APK anterior; se o Android acusar conflito de assinatura, não desinstalar sem antes confirmar backup dos dados locais. Uma chave de assinatura estável deve ser configurada antes de atualizações de teste recorrentes e da publicação.
- Testar em aparelho real: OWNER, ADMIN, FINANCE, SUPPORT, VIEWER e usuário comum.
- Testar importação com um relatório de ganhos real do Play Console e comparar os totais com o relatório de origem.
- Testar envio para um público pequeno antes de campanha geral; confirmar entrega FCM e estado dos destinatários.
- Testar criação/resposta de chamados em contas distintas.
- Testar abertura, gravação e reabertura dos PDFs e XLSX em leitores reais.
- Testar a política de suspensão e confirmar que assinatura e compras permanecem intactas.
- Fazer revisão de segurança e acessibilidade antes de mesclar o PR #12.
