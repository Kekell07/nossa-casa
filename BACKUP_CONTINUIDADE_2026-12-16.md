# Nossa Casa | Backup de continuidade

Data do checkpoint: 2026-12-16
Repositório: https://github.com/Kekell07/nossa-casa
Branch: main
Commit-base: 6ef7f01b861412a9d4f6dd19c58d9536883c6dc1
Projeto Supabase: fdzxdkhzcyeigqqunnji (São Paulo)

## Objetivo
Aplicativo Android de organização doméstica: tarefas, listas, calendário/lembretes e compartilhamento da rotina da casa. Plano gratuito útil com anúncios discretos e limitados. Planos pagos vitalícios, sem assinatura/renovação automática e sem anúncios.

## Preços e regras aprovadas
- Individual: gratuito.
- Casal: R$ 19,90, até 2 pessoas.
- Família: R$ 34,90, até 4 pessoas.
- Membro adicional: R$ 4,90 por pessoa acima de 4.
- Acesso vitalício vinculado à residência.
- Premium: casa compartilhada, convites/membros, tarefas sincronizadas, despesas/orçamento, relatórios/histórico, rotinas automáticas, listas ilimitadas, exportação/customização e sem anúncios.
- Gratuito: tarefas pessoais, listas de compras, calendário/lembretes e organização pessoal.

## Estado técnico confirmado
- GitHub conectado: Kekell07/nossa-casa.
- Supabase conectado: fdzxdkhzcyeigqqunnji.
- Android: AGP 8.7.3, Kotlin plugin 2.4.21, Java 17, compileSdk/targetSdk 35, minSdk 24.
- Supabase Kotlin BOM 3.9.0, auth-kt e Ktor Android 3.1.3.
- URL Supabase definida no build; publishable key pública configurada como fallback. Nunca colocar service_role no APK.
- Auth implementa login, cadastro, recuperação e atualização de senha; deep link nossacasa://auth-callback; PKCE.
- Tabelas existentes: store_products, payment_attempts, store_transactions, entitlements, provider_events.
- RLS ativo em 8 tabelas públicas conforme auditoria anterior.
- Produtos: casal lifetime 1990 BRL/2 lugares; família lifetime 3490 BRL/4 lugares; adicional 490 BRL/1 lugar.
- Nenhuma Edge Function publicada na última verificação.

## Pagamentos
- Provedor escolhido: PagBank, usando a conta do usuário.
- Desejado: Pix e cartão, checkout oficial, webhook validado criptograficamente e confirmação server-side.
- Conceder entitlement somente após status PAID confirmado no servidor.
- Webhook moderno usa x-payload-signature, ECDSA SHA-256 sobre o corpo bruto e chave pública oficial PagBank. Implementar idempotência e proteção contra replay.
- Ainda não há checkout nem fulfilment implementados.
- Não pedir token no chat. Quando Edge Functions estiverem prontas, usuário cria token no painel PagBank e cadastra como secret no Supabase.

## Histórico recente de build
- Commit dc203ad01ec12c39206c016f56c2e64ead1f780c: plugins Kotlin alinhados à stdlib 2.4.21; build seguinte falhou por DSL antiga de jvmTarget.
- Commit 6ef7f01b861412a9d4f6dd19c58d9536883c6dc1: migração para compilerOptions DSL.
- GitHub Actions run 49865650646 falhou em :app:compileDebugKotlin.
- Erro confirmado: import io.github.jan.supabase.auth.providers.Email não resolvido em Auth.kt. O import correto para esta API é io.github.jan.supabase.auth.providers.builtin.Email; erros de inferência nas chamadas são consequência do import não resolvido.
- APK não foi produzido nessa execução. Não apresentar APK de builds anteriores como versão atual.

## Próximos passos
1. Corrigir import Email e executar build/testes Android novamente.
2. Gerar APK debug apenas após build bem-sucedido; informar que é versão de teste, não publicação.
3. Testar autenticação em dispositivo/emulador e deep links; não afirmar testes manuais não executados.
4. Revisar schema e RLS Supabase; ler skill Supabase antes de qualquer ação no projeto.
5. Criar Edge Functions de checkout PagBank e webhook com assinatura, idempotência e concessão transacional de entitlement.
6. Fazer testes sandbox antes de produção.
7. Implementar sincronização de household, tarefas e despesas após auth/build estáveis.

## Segurança
- Nunca colocar segredo PagBank, service_role ou token privado no cliente Android, GitHub ou conversa.
- Não confiar no redirect do checkout para conceder acesso.
- Não declarar o app pronto até compilar, testar e validar os fluxos críticos.

## Atualização adicional (16/12/2026, etapa de dados compartilhados)
- Commit: 0eca46d9f532dadd90103f3d42e06bc51309cf1f.
- Criada e aplicada migration `household_shared_data`.
- Novas tabelas: `household_tasks`, `shopping_items`, `household_events`.
- As três tabelas têm RLS habilitado, políticas limitadas a membros ativos da residência e grants apenas para authenticated.
- Verificação Supabase confirmou as 3 tabelas e RLS ativo.
- Security Advisor: único aviso é `provider_events` sem política de cliente, intencional para impedir acesso direto do app aos eventos do provedor de pagamento.
- Build GitHub Actions acionado pelo commit: run 49869385175, ainda em andamento no momento deste backup.
- O app Android ainda não foi ligado a essas tabelas. A tela continua usando armazenamento local até concluir e validar a camada PostgREST.
- Nenhuma Edge Function de pagamento foi publicada. A credencial PagBank permanece necessária como secret do servidor; nunca solicitar ou inserir no código cliente.
- Política de distribuição: antes de vender funcionalidades digitais dentro da Play Store, definir o trilho de cobrança permitido pela Google Play. PagBank pode ser usado no checkout web independente, sujeito às regras aplicáveis.


## Atualização de integração cloud (16/12/2026)
- Commits adicionais: 7a4a2613318a53b0b3bc1e4d78ed5b30e8af2432 (dependência PostgREST), 8c12264075051bb63c9d72d68a412b1d4c0ad4e4 (repositório de dados), e9b570612dee4dde53434d3366b2a39f8341c548 (plugin instalado), 3fd68669aeaba87605665461cf4b9dabd93d8df8 e 2ad2ea6f5ee3c643cf473b89e5ef3667c815b7f5 (UI ligada ao banco e helpers de teste).
- O app passou a buscar tarefas, lista de compras e compromissos da residência autenticada no Supabase; novas inclusões, conclusão de tarefas e remoções são gravadas no banco.
- O banco usa o RPC ensure_personal_household para recuperar/criar residência pessoal somente após confirmação do e-mail.
- Realtime publication foi habilitada para as três tabelas de dados compartilhados. O cliente Android ainda precisa da assinatura Realtime para atualização instantânea enquanto a tela permanece aberta; atualmente carrega ao abrir o app.
- Migration correspondente: supabase/migrations/20261216_enable_household_data_realtime.sql.
- Build para o commit 2ad2ea6f5ee3c643cf473b89e5ef3667c815b7f5: GitHub Actions run 49870014815, ainda em execução no momento deste registro.
- PagBank, convites por e-mail, plano premium e fluxo de publicação Play Store ainda não estão concluídos. Nenhuma credencial privada foi gravada no repositório ou no APK.


## Validação da sincronização (16/12/2026)
- Commit Android mais recente: 99b58e9f51da7950ae6e3038d91715069f83bd0d.
- GitHub Actions run 49870482872: etapas de testes unitários, build debug e upload de artefato concluídas com sucesso.
- Artefato debug: `nossa-casa-debug-apk`, ID 17034460516, tamanho 20,686,542 bytes, SHA-256 `b7d67bef58de6e06735d77844c0814f49e2654a93ca5095d1fe701905430d99c`, expiração 2027-03-16.
- A tela atual carrega tarefas, compras e agenda da residência Supabase; operações de criar, marcar conclusão e excluir usam PostgREST autenticado.
- Enquanto o app permanece aberto, recarrega os dados da residência a cada 30 segundos.
- Banco: três tabelas incluídas na publicação supabase_realtime; a aplicação Android usa polling de 30s no MVP, não subscription WebSocket.
- Security/performance/health issues retornaram sem findings com severidade warning ou superior na última verificação.
- PagBank ainda não integrado a fluxo de pagamento operacional. Exige implementação de Edge Functions, configuração de segredo privado no Supabase e homologação sandbox. Não há credenciais PagBank no repositório.
- Não afirmar publicação pronta na Play Store. Este artefato é debug e ainda depende de testes em aparelho, política de cobrança da Play Store, assinatura de release e materiais de publicação.


## Atualização de autenticação e cadastro (16/12/2026)
- Commits de implementação: 7160275df19aee7a4fad8d6822654f748da57527 (tela de cadastro com confirmação/visibilidade de senha), b8d66bbf0842a8d88b78d8cd71c0b60ba676deac (atualização do estado de sessão após callback), 60d6c4812c426366eafeb33710281887c00beb99 (MainActivity singleTop), c84b558ba46bdce2029fdd2fff25b2b733c1d096 (validação de e-mail e senhas iguais), 12ccf9519dccf31d370fa6c2ab89bee595c00de6 (mostrar/ocultar e dicas também na redefinição), dca57b1a866a7db30be11166cbc3a5eec5961471 (ajuste final do callback).
- Cadastro exige e-mail com formato válido, senha de pelo menos 8 caracteres e confirmação idêntica.
- Campo de senha tem ação Mostrar/Ocultar. A confirmação acompanha a mesma visibilidade.
- Tela sugere combinar letras maiúsculas, minúsculas, números e símbolos; orientação de força, não exigência adicional.
- Redefinição de senha também tem dois campos, opção de visibilidade e orientação de força.
- Deep link Android nossacasa://auth-callback permanece configurado; Activity usa singleTop, e o estado de autenticação é reavaliado após callback PKCE.
- Projeto Supabase verificado como ACTIVE_HEALTHY.
- Redirect URL foi adicionada pelo usuário no painel Supabase. A confirmação real por e-mail ainda precisa de teste com um cadastro novo e clique no link recebido; não afirmar que o fluxo de ponta a ponta foi validado.
- Build APK desta alteração ainda precisa ser verificado no GitHub Actions. Não reutilizar APK anterior como se contivesse estas mudanças.


## Checkpoint consolidado de continuidade (16/12/2026, atualização final desta sessão)
- Projeto: Nossa Casa Android, repositório principal Kekell07/nossa-casa, branch main; backend Supabase project ref fdzxdkhzcyeigqqunnji, região sa-east-1, status ACTIVE_HEALTHY.
- Estado do produto: app Android de organização doméstica; tarefas, compras e agenda conectadas ao Supabase via PostgREST, com recarga periódica de 30 segundos. Tabelas household_tasks, shopping_items e household_events com RLS e publicação Realtime habilitada. Ainda não há assinatura WebSocket no app.
- Cadastro: valida formato de e-mail, mínimo de 8 caracteres e igualdade entre senha e confirmação. Ambos os campos têm Mostrar/Ocultar. Dicas visuais indicam uso de maiúsculas, minúsculas, números e símbolos. A mesma orientação e confirmação estão na redefinição de senha.
- Auth: Supabase Auth com PKCE; redirect URI nossacasa://auth-callback. O usuário confirmou que adicionou essa URI em Auth > URL Configuration > Redirect URLs no painel. MainActivity singleTop e callback atualiza estado de sessão após deep link.
- PagBank: ainda não há checkout/Edge Functions operacionais. Plano comercial definido: casal R$19,90 vitalício/2 lugares; família R$34,90 vitalício/4 lugares; assento adicional R$4,90 vitalício. Pix/cartão desejados. Token só como Supabase Secret, nunca no app/repo/chat. Webhook deverá validar x-payload-signature ECDSA SHA-256 no corpo bruto, idempotência e só conceder acesso após PAID.
- Distribuição: APK debug para teste, não release. Antes da Play Store: resolver política de cobrança de bens digitais, assinatura release, materiais da loja e teste em dispositivos. Não afirmar pronto para publicação.
- Marca: símbolo vetorial familiar/arquitetônico definido para app e e-mails; usuário pediu explicitamente que não sejam enviadas mais imagens no chat.
- Histórico de commits auth: 7160275df19aee7a4fad8d6822654f748da57527; b8d66bbf0842a8d88b78d8cd71c0b60ba676deac; 60d6c4812c426366eafeb33710281887c00beb99; c84b558ba46bdce2029fdd2fff25b2b733c1d096; 12ccf9519dccf31d370fa6c2ab89bee595c00de6; dca57b1a866a7db30be11166cbc3a5eec5961471.
- Ação de build run 49886143874 (commit dca57b1) falhou em compileDebugKotlin: duas quebras de linha foram gravadas literalmente como caracteres \\n em MainActivity.kt, linhas 35 e 41. Causa identificada nos logs. Correção enviada no commit 79003e9d921c5eb338f207191025d3a0f90b774c substituindo os caracteres literais por quebras de linha Kotlin reais.
- O build após o commit 79003e9d921c5eb338f207191025d3a0f90b774c precisa ser verificado. O run 49886143874 não gerou APK (testes falharam antes do build e upload, artefatos vazios).
- Próxima ação obrigatória: acompanhar GitHub Actions para commit 79003e9; corrigir qualquer erro de compilação; só então compartilhar o APK atualizado. Depois testar cadastro novo, e-mail de confirmação e retorno ao app em aparelho real.
- Segurança: não armazenar senhas de usuário, tokens privados, service_role ou credenciais PagBank no repositório, APK ou backups.


## Atualização adicional de continuidade (16/12/2026, sessão de finalização)
- Build confirmado: GitHub Actions run 49886523981, commit 79003e9d921c5eb338f207191025d3a0f90b774c, conclusão SUCCESS. Testes unitários passaram, assembleDebug passou e artifact `nossa-casa-debug-apk` foi publicado (artifact ID 17041451487).
- APK desse build foi baixado e conferido. SHA-256: `5aef673a1b4414ff4363ad4e23599280a26f225cdd61310ded5e14168f92fc15`. É debug/teste, não release assinada. Esse APK antecede os ajustes de navegação rápida e visibilidade na recuperação de senha descritos abaixo.
- Melhorias posteriores no código:
  - Commit `462fca5b10c4f30c56a721d77ffad6de60b84859`: cartões de acesso rápido da tela inicial agora navegam para Compras e Agenda, em vez de serem apenas decorativos.
  - Commit `191543375c92800cfc76b9d170c9310a559cd99b`: controles Mostrar/Ocultar adicionados aos dois campos da tela de redefinição de senha.
  - Commits `2274354331918fea2dcfbd4fb3b0bf7f2eb21095` e `6a5af93c55c5cb7207df1f7aadcc0b1fbab9acc4`: marca vetorial dos modelos de e-mail alinhada ao ícone vetorial do app.
- Build de validação dos ajustes mais recentes está em execução/na fila: run 49887366733, commit 6a5af93c55c5cb7207df1f7aadcc0b1fbab9acc4. Não distribuir o APK antigo como se contivesse essas melhorias. Aguardar conclusão e artifact novo.
- Auditoria Supabase em 16/12: projeto ACTIVE_HEALTHY; RLS ativado nas tabelas públicas. provider_events sem policy é intencional: escrita/consulta apenas pelo backend, nunca pelo cliente. Não existem Edge Functions publicadas.
- Alertas Supabase: proteção contra senhas vazadas está desativada (ativar no painel Auth quando possível); índices ausentes nas FKs created_by de household_tasks, shopping_items e household_events são avisos de desempenho, não bloqueios de segurança.
- Catálogo no banco: casal R$19,90 e família R$34,90 (web_pix), assento adicional R$4,90. Os produtos estão ativos no catálogo, mas não existe checkout nem confirmação segura implantada. Não habilitar cobrança real.
- Política Play atual consultada: no Brasil existe programa de User Choice Billing para apps não relacionados a jogos em celular/tablet; exige cadastro do desenvolvedor como empresa, inscrição no Play Console, APIs alternativas do Google Play, suporte/disputas e reporte de transações em até 24 horas, além de taxas aplicáveis. Sem inscrição, não mostrar checkout PagBank/PIX para desbloquear recursos digitais em app distribuído pela Play Store.
- Pendências que impedem declarar “pronto para lançamento”: teste real de cadastro e confirmação de e-mail em aparelho; teste multi-conta/compartilhamento (convites ainda não implementados); implementação e sandbox de pagamento com provedor e política Play escolhida; ads ainda não integrados; assinatura de release/AAB e chave segura; ficha da Play Store, política de privacidade e testes em dispositivo real.


## Checkpoint de compatibilidade Play Store e interface (16/12/2026)
- Interface:
  - Commit `462fca5b10c4f30c56a721d77ffad6de60b84859`: atalhos da Home navegam para Compras e Agenda.
  - Commit `191543375c92800cfc76b9d170c9310a559cd99b`: Mostrar/Ocultar nos campos da redefinição de senha.
  - Commit `6a5af93c55c5cb7207df1f7aadcc0b1fbab9acc4`: ícone vetorial nos templates HTML de confirmação e recuperação alinhado ao drawable do app.
  - Commit `f03fe12e2efeb90544c058c519089b6a5d32bfe0`: telas de Compras e Agenda receberam rolagem vertical para listas longas/telas pequenas.
- Compatibilidade de publicação:
  - Google Play exige API 36 para novos apps e atualizações a partir de 31/08/2026. Fonte oficial consultada: https://support.google.com/googleplay/android-developer/answer/11926878?hl=pt-br
  - Projeto atualizado para compileSdk 36 e targetSdk 36; AGP 8.11.1; Gradle 8.13; Android SDK platform 36 e build-tools 36.0.0.
  - Commits: AGP `c7ed2ef75c3f43cac105c2efa73914c472aea63c`; compileSdk `684fa69540a6c28a73fd30cf40a6cf8ec9094226`; workflow SDK/Gradle `acbbc8e97c6328d613eed0a79c5a050fef155d9f`; targetSdk36 `1f917004e9aec1dc87ec603ae35b951177550674`.
  - Builds de commits intermediários falharam porque ainda usavam workflow antigo com Gradle 8.9, incompatível com AGP 8.11.1 (requer 8.13). Workflow foi atualizado depois para 8.13 e SDK36.
  - Build de validação do commit final `1f917004e9aec1dc87ec603ae35b951177550674`, run 49887740464, estava em execução no momento deste checkpoint. Aguardar conclusão dos testes, build APK e upload; não substituir pelo APK anterior.
- O APK debug anteriormente baixado (run 49886523981, commit 79003e9) tem SHA-256 `5aef673a1b4414ff4363ad4e23599280a26f225cdd61310ded5e14168f92fc15`, mas não contém as melhorias de navegação, rolagem, visibilidade de senha, logo de e-mail e API36. Não usar como versão final.
- Play alternative billing no Brasil: user-choice billing disponível para apps não-game em celular/tablet, condicionado a desenvolvedor registrado como empresa, inscrição formal no Play Console, integração das Alternative Billing APIs, suporte e reporte de transações autorizadas em até 24h. Fonte: https://support.google.com/googleplay/android-developer/answer/12570971?hl=en
- Limitações externas ainda necessárias: teste real de cadastro/confirm email e sincronização em dois aparelhos; convites de membros não implementados; Edge Functions e checkout não publicados; ads não integrados; e-mail templates HTML no repositório ainda precisam ser copiados para Auth > Email Templates do Supabase; proteção contra senhas vazadas desativada no Auth; exclusão de conta e fluxo de suporte/privacidade; chave de assinatura e AAB de release. Não declarar app pronto para cobrança ou Play Store antes de concluir e testar.


## Build Android 16 validado (16/12/2026, conclusão)
- Run GitHub Actions `49887740464` concluído com SUCCESS no commit `1f917004e9aec1dc87ec603ae35b951177550674`.
- Todos os passos passaram: setup JDK 17/Gradle, instalação/verificação Android SDK 36, testes unitários, assembleDebug e upload do APK.
- Artifact: `nossa-casa-debug-apk`, ID `17041741181`, ZIP SHA-256 `04bcbbeb32e8e33d1624e6f475d45ad55a1d7127c3693798b33d60b6957cf1b9`.
- APK extraído e verificado no ambiente: `app-debug.apk`, tamanho 21,143,371 bytes, SHA-256 `21098f7241a0cb055848d1c154688489871e97aa9ee3952f7df0936328815995`.
- Esse APK inclui os ajustes de interface descritos acima e targetSdk/compileSdk 36. É um APK debug para instalação e teste, não AAB/release assinado.
- Link do run: https://github.com/Kekell07/nossa-casa/actions/runs/49887740464
- Próxima etapa obrigatória: instalar no Android real e testar cadastro, confirmação por e-mail com deep link `nossacasa://auth-callback`, login, criar tarefas/compras/eventos e confirmar atualização entre duas contas/dispositivos. Build verde não substitui teste de aparelho real.
