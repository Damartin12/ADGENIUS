# AdGenius AI

Aplicativo Android nativo em Kotlin + Jetpack Compose para criar, organizar e sincronizar anúncios com apoio de IA.

## Experiência do aplicativo

- Estúdio de criação com identidade visual renovada, cores vivas, cartões de destaque e navegação inferior.
- Criação de anúncios para Instagram, Facebook, TikTok e Shopee.
- Escolha de tom: persuasivo, elegante, descontraído ou urgência.
- Envio opcional de foto do produto para análise visual.
- Geração de título, subtítulo, texto, benefícios, chamada para ação, legenda e hashtags.
- Pesquisa de preços comparáveis quando a pesquisa web encontra fontes adequadas.
- Exibição de fontes clicáveis e aviso para conferir preço e estoque antes de publicar.
- Biblioteca local e sincronização dos anúncios com Supabase.
- Login e cadastro com renovação automática de sessão.

## IA e pesquisa de preços

A geração é executada no backend pela Supabase Edge Function `generate-ad`, usando Groq. A chave `GROQ_API_KEY` deve permanecer exclusivamente nos Secrets do Supabase; nunca colocar uma chave privada de IA no APK.

A análise de imagem usa um modelo de visão disponível na Groq. A pesquisa de preços usa a ferramenta de pesquisa web do provedor e deve priorizar produtos equivalentes no mercado brasileiro. O aplicativo deve tratar preços como referências de pesquisa, não como garantia de preço, estoque ou frete. Quando não houver fonte confiável, a pesquisa deve indicar que não encontrou comparáveis.

## Planos cadastrados no Supabase

| Plano | Preço mensal | Anúncios/mês | Vídeos/mês |
|---|---:|---:|---:|
| Free | R$ 0,00 | 3 | 0 |
| Pro | R$ 29,90 | 100 | 5 |
| Business | R$ 49,90 | 300 | 12 |
| Premium | R$ 79,90 | 600 | 20 |

Os preços e limites são parâmetros do banco e podem ser atualizados. As assinaturas pagas ainda não são cobradas nem ativadas automaticamente. Não liberar acesso pago sem integrar e validar Google Play Billing e a confirmação da compra no backend. A geração de vídeos depende de um provedor externo de vídeo e processamento seguro no servidor.

## Supabase

Projeto: `fptbeszwjgnyunkvnkeh`.

Tabelas principais:
- `ads`: anúncios salvos por usuário.
- `subscription_plans`: catálogo de planos e cotas.
- `profiles`: perfil e papel do usuário.
- `user_subscriptions`: assinatura vigente.
- `generation_usage`: consumo de créditos.

As tabelas expostas usam Row Level Security. As cotas são verificadas no servidor pela RPC `consume_generation_credit`. As fotos são armazenadas no bucket privado `product-photos`, com caminhos isolados por usuário.

## Segurança

- O APK usa somente a chave publishable do Supabase.
- A chave de serviço do Supabase e a chave Groq nunca devem ser incluídas no aplicativo.
- Manter RLS habilitado e políticas restritas ao proprietário dos registros.
- Habilitar proteção contra senhas comprometidas nas configurações de Auth do Supabase.
- Conferir as recomendações dos Database Advisors antes de produção.

## Compilar APK

O GitHub Actions compila um APK de depuração em pushes para `main` e branches `chore/**`, além de pull requests para `main`.

Requisitos: JDK 17, Android SDK 35 e Gradle 8.9.

Artefato: `AdGeniusAI-APK`.

## Próximas etapas para produção

- Validar compilação e comportamento em dispositivos Android reais.
- Integrar Google Play Billing com validação de compra no servidor.
- Integrar o provedor de geração de vídeos.
- Implementar exclusão remota e sincronização completa do histórico.
- Adicionar testes automatizados de interface, autenticação, cotas e respostas da IA.
- Ativar alertas de falhas e métricas de uso.
