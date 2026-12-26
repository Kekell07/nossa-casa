# Pagamentos e proteção de acesso | Nossa Casa

## Regras imutáveis
- O cliente Android/iOS nunca decide se uma compra foi paga ou se um plano está ativo.
- A confirmação vem do provedor oficial e é validada no servidor.
- O plano é atribuído à residência (household), não ao aparelho.
- Cada compra/evento é processado de forma idempotente. Repetições não duplicam acesso nem assentos.
- Em dúvida, divergência ou indisponibilidade, marcar `review_required`, preservar o comprovante e não conceder privilégio até a verificação. Nunca apagar a compra.
- Reembolso, chargeback, cancelamento ou revogação do provedor atualizam o direito de acesso conforme o produto e a política publicada.
- A conta precisa estar autenticada e com e-mail confirmado antes de comprar, criar residência ou aceitar convite. OAuth só conta como verificado quando o provedor retorna e o Supabase confirma o e-mail.

## Trilhos de pagamento por plataforma
### Android distribuído pela Google Play
Usar Google Play Billing para as assinaturas digitais dentro do app, salvo se houver adesão formal a um programa de faturamento alternativo aplicável. Criar assinaturas auto-renováveis mensais e anuais para Casal e Família, além de uma assinatura mensal para cada integrante adicional. Não oferecer modalidade anual para integrante adicional. Configurar os planos-base e ofertas no Play Console, com IDs estáveis, períodos e preços aprovados. A validação deve consultar a Google Play Developer API no backend, conferir package name, product/base plan ID, purchase token, estado da assinatura, período de expiração e usuário/household associado. Confirmar a compra somente após o servidor persistir a validação. Consumir notificações RTDN via Pub/Sub como sinal para consultar novamente a API oficial, nunca como prova suficiente isolada. Cancelamento impede a próxima renovação; o acesso permanece até o fim do período pago, salvo revogação ou reembolso.

### iOS distribuído pela App Store
Usar Apple In-App Purchase (StoreKit) com assinaturas auto-renováveis para Casal e Família e assinatura mensal para integrante adicional, caso haja distribuição iOS. O backend valida JWS/transaction e App Store Server API; processa App Store Server Notifications V2, incluindo renovação, expiração, cancelamento, refund/revocation. Implementar gerenciamento e restauração de assinaturas. Vincular transação à conta Nossa Casa com identificador estável de appAccountToken quando suportado.

### Pix / web
Não adicionar Pix como atalho dentro do app distribuído nas lojas sem confirmar que a política e o programa da loja permitem esse fluxo. Para checkout web independente, escolher um PSP (ex.: Mercado Pago) e validar assinatura do webhook, consultar o pagamento pela API do PSP, conferir valor, moeda, status, referência interna e beneficiário. QR Code ou print enviado pelo usuário nunca é prova de pagamento. Não ativar o caminho web_pix antes de decisão de distribuição e revisão das regras aplicáveis.

## Fluxo seguro de compra
1. App autenticado pede ao backend uma intenção de compra com SKU permitido e household_id.
2. Backend exige JWT válido, e-mail confirmado, membership/admin válido, SKU ativo e preço/canal correto.
3. Backend cria payment_attempt com idempotency_key aleatória e retorna apenas os dados necessários para abrir a compra na loja.
4. A loja processa o pagamento. O app envia o token/transaction reference ao backend, mas isso é apenas um identificador, não uma confirmação.
5. Backend consulta Google/Apple/PSP usando credenciais secretas armazenadas em Edge Function Secrets. Confere produto, pacote/app, estado, moeda/valor quando aplicável, token e vínculo de conta.
6. Backend grava transação, evento idempotente e entitlement em uma transação de banco. O entitlement só nasce depois da verificação oficial.
7. App consulta entitlement no servidor e atualiza a interface. Nunca confia em SharedPreferences, metadados do usuário, flag local ou resposta do próprio cliente.
8. Notificações posteriores de refund/revoke repetem a validação oficial e atualizam entitlement; falhas transitórias entram em retry e alertas.

## Proteções contra falhas e fraude
- Idempotência por provedor + transaction ID/purchase token + event ID.
- Constraints UNIQUE no banco para impedir dupla contabilização.
- Estados explícitos: pending, verified, refunded, revoked, rejected, review_required.
- Auditoria append-only de notificações do provedor, sem guardar dados de cartão.
- Webhooks com validação criptográfica/autenticidade, limite de tamanho, rate limiting e replay protection.
- Segredos só no backend; nunca no APK, GitHub, logs ou tabelas legíveis pelo cliente.
- RLS em todas as tabelas expostas. Cliente pode ler seu estado, nunca escrever compras/entitlements.
- Alertas para webhook falho, divergência de preço/produto, compra pendente prolongada e erro de sincronização.
- Reconciliação agendada consultando compras recentes na API da loja para reparar notificações perdidas.
- Backup do banco, restauração testada, monitoramento e política de retenção.
- Testes de sandbox para compra, cancelamento, reembolso, duplicação de webhook, token inválido, conta diferente, reinstalação e troca de aparelho.

## Identidade e e-mail
- Supabase Auth com confirmação de e-mail obrigatória para senha/e-mail.
- Google e Apple OAuth com callback HTTPS allowlisted e validação de issuer/audience/nonce pelo fluxo oficial.
- Vincular provedores a uma conta existente somente após reautenticação dos dois lados; não mesclar contas só porque os e-mails parecem iguais.
- Recuperação de senha com token de uso único e expiração; limitar tentativas e respostas que revelem se um e-mail existe.
- Sessões persistidas em armazenamento seguro no aparelho; logout remoto e revogação de sessões em caso de risco.
- Alteração de e-mail exige confirmação do endereço novo (e, conforme configuração, do antigo).

## Catálogo comercial atualizado (proposta)
- Individual: grátis, 1 pessoa.
- Casal: R$ 9,90/mês ou R$ 99,00/ano, até 2 pessoas.
- Família: R$ 17,99/mês ou R$ 179,90/ano, até 4 pessoas.
- Integrante adicional: R$ 4,99/mês por pessoa adicional, sem opção anual.
- Os planos anuais Casal e Família custam o equivalente a 10 mensalidades (2 meses de desconto).
- Os planos pagos são assinaturas recorrentes: mensal ou anual para Casal/Família e somente mensal para integrante adicional. O cancelamento impede a próxima renovação; o acesso permanece até o fim do período pago, respeitadas as regras da loja e os direitos do consumidor.
- Estes são os preços comerciais definidos para configuração. Google Play/App Store podem exigir tiers e apresentar preços localizados; confirmar os valores finais no console antes de publicar.
- Não reativar os SKUs antigos de compra única/lifetime nem o checkout Pix sandbox para esta oferta recorrente.

## O que ainda bloqueia ativação real
A interface Android já apresenta a nova tabela de preços, mas a compra foi desativada temporariamente para não oferecer o antigo Pix de pagamento único. Ainda falta implementar Google Play Billing Subscriptions, configurar os base plans mensal/anual de Casal e Família e a assinatura mensal de integrante adicional, validar compras e renovações no backend, processar RTDN, gerenciar cancelamentos/expirações/reembolsos e testar os cenários de sandbox. Não ativar cobrança real até concluir e testar esses pontos.
