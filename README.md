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
- `ai/`: a IA. `Prompts.kt` é o que ela lê antes de cada passo, `Reader.kt` confere o que ela responde, `Questions.kt` decide quando chamar e guarda tudo.
- `ui/`: o nosso próprio kit de UI, com as cores e a Literata.
- `gradle/libs.versions.toml`: todas as versões.

O código fica em `app/src/main/kotlin/com/vinijnq/diari/`.

## Onde o diário fica

No celular, sem cópia em outro lugar: apagar o app apaga o diário. Tudo em `files/`, um arquivo por dia:

- `dias/`: o texto, salvo a cada tecla. A IA nunca escreve aqui.
- `perguntas/`: as marcas, as perguntas e as respostas.
- `caderno/`: o que a IA anota de cada dia, só pra achar ele de novo depois. Pode apagar a pasta: ela refaz.

## O que sai do celular

Nada, até ter uma chave do OpenRouter e um modelo na config. Depois, só em dois momentos: ao terminar o dia e ao tocar em "Mais fundo".

Vai o dia de hoje. Com poucas semanas de diário, vão também os dias antigos inteiros. Depois disso vão as anotações do caderno, e inteiros só os dias que ela escolher, no máximo quatro.

Todo pedido proíbe provedor que coleta ou treina com o texto. Primeiro procura um que não guarda nada (`zdr`). Se o modelo não tem nenhum, aceita um que diz não coletar. Se nem isso, não manda.

A única coisa que usa a internet é o OpenRouter: os ajustes buscam a lista de modelos e conferem a chave. A chave fica cifrada pelo Android Keystore, e nem ela nem o texto vão pra log nenhum.

## Sem Material

Nada de `material`, `material3` ou `material-icons`, nem puxado por outra biblioteca. O `ui-tooling` fica de fora por isso: ele traz o `material3` junto.
