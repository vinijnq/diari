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

- `DiariApp.kt`: a raiz do app, com as páginas dos dias e a lista.
- `diary/`: os dias, quando um vira o outro e como tudo é salvo.
- `page/`: a página, o texto, o cursor e o gesto de terminar.
- `days/`: a lista de dias, a busca e o apagar.
- `settings/`: os ajustes, a chave e os modelos do OpenRouter.
- `lock/`: abrir com a digital ou a senha do celular.
- `example/`: como as marcas e as perguntas da IA vão ficar. Ainda escondida.
- `ui/`: o nosso próprio kit de UI, com as cores e a Literata.
- `gradle/libs.versions.toml`: todas as versões.

O código fica em `app/src/main/kotlin/com/vinijnq/diari/`.

## O diário fica só no celular

Um arquivo de texto por dia, em `files/dias/`, salvo a cada tecla. Não tem cópia em outro lugar: apagar o app apaga o diário.

A única coisa que usa a internet é o OpenRouter: os ajustes buscam a lista de modelos e conferem a chave. A chave fica cifrada pelo Android Keystore, e nem ela nem o texto vão pra log nenhum.

## Sem Material

Nada de `material`, `material3` ou `material-icons`, nem puxado por outra biblioteca. O `ui-tooling` fica de fora por isso: ele traz o `material3` junto.
