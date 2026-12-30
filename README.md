# diari

App Android em Kotlin com Jetpack Compose, sem Material.

## Rodar

Precisa do JDK 21 e do SDK do Android 37.2.

```sh
./gradlew :app:installDebug
```

## Onde fica cada coisa

- `app/src/main/kotlin/com/vinijnq/diari/DiariApp.kt`: a raiz do app, por enquanto uma tela em branco.
- `app/src/main/kotlin/com/vinijnq/diari/ui/`: o nosso próprio kit de UI.
- `gradle/libs.versions.toml`: todas as versões.

## Sem Material

Nada de `material`, `material3` ou `material-icons`, nem puxado por outra biblioteca. O `ui-tooling` fica de fora por isso: ele traz o `material3` junto.
