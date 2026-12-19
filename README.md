# AdGenius AI

Aplicativo Android nativo em Kotlin + Jetpack Compose para criação e organização de textos de anúncios, com autenticação e sincronização pelo Supabase.

## Estado atual

- Navegação entre Criar, Anúncios e Planos.
- Seleção e envio privado de foto do produto (JPG, PNG e WEBP, até 10 MB).
- Geração local de rascunhos de título, descrição e hashtags. **Ainda não é geração por IA nem análise visual da foto.**
- Histórico local e sincronização de anúncios no Supabase.
- Login e cadastro Supabase, com renovação automática do access token usando refresh token.
- Limites de geração de anúncios validados no servidor, não apenas no aparelho.
- Planos cadastrados no banco: Free, Pro, Business e Premium, com cotas mensais configuráveis.

## Planos configurados no Supabase

| Plano | Preço mensal configurado | Anúncios/mês | Vídeos/mês |
|---|---:|---:|---:|
| Free | R$ 0 | 3 | 0 |
| Pro | R$ 29,90 | 100 | 5 |
| Business | R$ 49,90 | 300 | 12 |
| Premium | R$ 79,90 | 600 | 20 |

Os valores e limites são parâmetros iniciais editáveis no banco. **As assinaturas pagas ainda não estão cobrando nem sendo ativadas automaticamente.** Não liberar plano pago sem integrar e validar Google Play Billing e um backend de confirmação de compra.

## Supabase

Projeto configurado: fptbeszwjgnyunkvnkeh.

Migrações:
1. 001_initial_schema.sql — anúncios e bucket privado de fotos.
2. 002_plans_and_usage.sql — planos, perfis, assinaturas, registro de uso e RPC consume_generation_credit.
3. 003_security_hardening.sql — políticas de administrador e endurecimento de permissões/RPC.

As migrações 002 e 003 foram aplicadas no projeto Supabase conectado e verificadas. A RPC foi testada com contexto autenticado em transação revertida: o plano Free autorizou uma geração e informou 2 restantes. O teste foi revertido, sem consumir crédito real.

Nunca colocar service-role key, chave privada de IA, segredo de pagamento ou credenciais administrativas no APK. A chave publishable/client usada no app não substitui autorização por RLS.

## O que ainda falta para produção

- Integração de provedor de IA no backend para gerar textos realmente personalizados e analisar fotos.
- Provedor de geração de vídeo e armazenamento/entrega de vídeos.
- Google Play Billing, validação de recibos e atualização automática de assinaturas.
- Painel administrativo web com gestão de usuários, planos, anúncios, assinaturas e monitoramento.
- Testes automatizados e validação de compilação em dispositivo real.

## Compilar APK

O GitHub Actions compila um APK de depuração em pushes para a branch principal e branches de trabalho, além de pull requests para main. O artefato chama-se AdGeniusAI-APK.

Requisitos: JDK 17, Android SDK 35 e Gradle 8.9.

## Segurança

- Não usar service-role key no cliente Android.
- Manter RLS habilitado nas tabelas expostas.
- As cotas são verificadas pela RPC no banco.
- As fotos ficam no bucket privado e cada usuário acessa apenas sua pasta.
- Habilitar a proteção de senhas vazadas no painel Supabase Auth antes da produção.
