# Organização do projeto Nossa Casa

## Identidade
- Repositório exclusivo: `Kekell07/nossa-casa`
- Aplicativo: Nossa Casa
- Plataforma: Android nativo, Kotlin e Jetpack Compose
- Backend exclusivo: projeto Supabase `fdzxdkhzcyeigqqunnji`

## Estrutura
- `app/src/main/`: código-fonte Android, telas, autenticação, repositórios e recursos.
- `app/src/test/`: testes automatizados.
- `supabase/migrations/`: alterações versionadas do banco de dados deste aplicativo.
- `supabase/templates/`: modelos de e-mail de autenticação deste aplicativo.
- `supabase/bootstrap.sql`: configuração inicial documentada do banco.
- `docs/`: documentação técnica, decisões, segurança, pagamentos e status.
- `.github/workflows/android.yml`: testes e compilação Android.

## Regras para manter os projetos separados
1. Não colocar código, telas, ícones, configurações ou documentação do Roda no Lucro Motoboy aqui.
2. Não reutilizar URLs, chaves, esquemas de autenticação, deep links ou tabelas do backend de outro aplicativo.
3. O deep link deste app é `nossacasa://auth-callback`. Não substituir pelo esquema do Roda no Lucro.
4. Segredos privados nunca devem ser versionados. Usar GitHub Actions Secrets ou o gerenciador seguro do serviço correspondente.
5. Toda migração SQL deve ficar em `supabase/migrations/` e ser específica do Nossa Casa.
6. Manter os arquivos de build e os caminhos esperados pelo workflow Android.

## Publicação e validação
- Workflow: `.github/workflows/android.yml`
- Executa testes unitários e gera APK debug.
- Antes de publicar, validar autenticação, compartilhamento entre contas, RLS, recuperação de senha e build release.
- Não considerar pagamento, plano premium ou integração comercial concluídos sem validação real documentada.

## Documentos de referência
- `README.md`: visão geral, recursos e pendências.
- `BACKUP_CONTINUIDADE_2026-12-16.md`: histórico de continuidade.
- `docs/STATUS_FECHAMENTO_2026-12-16.md`: status registrado.
- `docs/PAGAMENTOS_E_SEGURANCA.md`: decisões e cuidados de pagamentos e segurança.
