# AdGenius AI

Aplicativo Android nativo para criar anúncios de produtos com apoio de IA.

## Estado atual
Esta primeira versão contém a interface Android em Kotlin + Jetpack Compose, seleção de foto, escolha de canal e campo de detalhes. A geração real por IA, pesquisa de preços, autenticação, histórico em nuvem e pagamentos ainda precisam ser integrados.

## Compilar APK
O GitHub Actions compila automaticamente um APK de depuração em cada envio para a branch main. Também é possível iniciar manualmente em Actions > Build AdGenius AI APK > Run workflow.

O APK fica disponível nos artefatos da execução com o nome AdGeniusAI-APK.

## Requisitos
- JDK 17
- Android SDK 35
- Gradle 8.9

## Segurança
Não coloque chaves privadas de IA ou credenciais administrativas no aplicativo. Integrações futuras devem passar por backend seguro. Preços devem apresentar fonte e data; sem evidência, não inventar valores.
