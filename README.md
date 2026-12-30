# diari

App Android em Kotlin com Jetpack Compose, sem Material.

## Rodar

Precisa do JDK 21 e do SDK do Android 37.2.

```sh
./gradlew :app:installDebug
```

## Instalar no celular

Cada mudança que entra na `main` vira uma versão nova, que instala por cima da anterior: [baixar o APK](https://github.com/vinijnq/diari/releases/latest/download/diari.apk).

A assinatura vem do secret `SIGNING_KEY`. Essa chave nunca pode mudar: com outra, o Android só instala depois de apagar o app, e o diário vai junto. Sem o secret, o CI compila e testa, mas não publica.

## Onde fica cada coisa

- `app/src/main/kotlin/com/vinijnq/diari/DiariApp.kt`: a raiz do app, por enquanto uma tela em branco.
- `app/src/main/kotlin/com/vinijnq/diari/ui/`: o nosso próprio kit de UI.
- `gradle/libs.versions.toml`: todas as versões.

## Sem Material

Nada de `material`, `material3` ou `material-icons`, nem puxado por outra biblioteca. O `ui-tooling` fica de fora por isso: ele traz o `material3` junto.
