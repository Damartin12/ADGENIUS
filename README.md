# AdGenius AI

Aplicativo Android nativo em Kotlin + Jetpack Compose para preparar textos de anúncios de produtos.

## Versão 1.1.0
- Navegação funcional entre Criar, Anúncios e Planos.
- Seleção de imagem do produto.
- Geração local de título, descrição e hashtags com base nas informações digitadas.
- Histórico de até 100 anúncios salvo localmente no aparelho.
- Limite de 3 gerações gratuitas por mês, controlado localmente.
- Tela de planos Free, Pro (R$ 29,90/mês) e Premium (R$ 79,90/mês).

## Limitações que ainda exigem integração
- A geração atual é baseada em modelos locais de texto, não em IA generativa nem análise visual da foto.
- A seleção de plano é apenas demonstrativa. Não há cobrança, autenticação de assinante nem liberação de créditos pagos.
- Os créditos de vídeo são a oferta planejada dos planos; geração de vídeo ainda exige provedor externo, backend e controle de uso.
- Pesquisa automática de preços e sincronização de histórico na nuvem ainda não estão conectadas.

## Compilar APK
O GitHub Actions compila automaticamente um APK de depuração em cada envio para a branch main. O artefato chama-se AdGeniusAI-APK.

Requisitos: JDK 17, Android SDK 35 e Gradle 8.9.

## Segurança
Não inserir chaves privadas de IA, vídeo ou credenciais administrativas no APK. Integrações futuras devem usar backend seguro. Nunca inventar preços de mercado; resultados de pesquisa devem mostrar fonte e data.
