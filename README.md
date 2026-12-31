# diari

App Android em Kotlin com Jetpack Compose, sem Material.

## Rodar

Precisa do JDK 21, Android SDK 37.2, NDK 28.2.13676358, CMake 3.22.1, Git e Rustup.
O APK contém somente `arm64-v8a` (Android de 64 bits em ARM). Aparelhos ou emuladores sem suporte
a essa ABI não conseguem instalar a versão; os testes Robolectric ainda podem rodar no computador.

O Rust e o alvo Android ficam em `rust-toolchain.toml`. A primeira compilação busca só o código
do [TinyASR](https://github.com/dkaraush/tinyasr) numa revisão fixa, sem incluir os modelos no APK.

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
- `days/`: a lista de dias, a busca, o apagar, as pessoas e a releitura.
- `settings/`: os ajustes, a chave e os modelos do OpenRouter.
- `lock/`: abrir com a digital ou a senha do celular.
- `ai/`: a IA. `Prompts.kt` é o que ela lê antes de cada passo, `Reader.kt` confere o que ela responde, `Questions.kt` decide quando chamar e guarda tudo, `Pins.kt` cuida do que começa num dia e termina em outro, e `People.kt` sabe quem é quem.
- `voice/`: o ditado em português, direto no celular.
- `ui/`: o nosso próprio kit de UI, com as cores e a Literata.
- `ui/glass/`: o vidro, os botões que flutuam e os painéis. As regras dele estão em [docs/liquid-glass.md](docs/liquid-glass.md).
- `gradle/libs.versions.toml`: todas as versões.

O código fica em `app/src/main/kotlin/com/vinijnq/diari/`.

## Onde o diário fica

No celular, sem cópia em outro lugar: apagar o app apaga o diário. Tudo em `files/`, um arquivo por dia:

- `dias/`: o texto, salvo a cada tecla. A IA nunca escreve aqui.
- `perguntas/`: as marcas, as perguntas e as respostas.
- `pins/`: o que começa e o que termina em cada dia, e o que tu escolheu.
- `pessoas.json`: o que tu corrigiu sobre quem é quem. Só tu escreve aqui, e não dá pra refazer.
- `caderno/`: o que a IA anota de cada dia, só pra achar ele de novo depois. Pode apagar a pasta: ela refaz.

## Pins

No dia 2 tu escreve que vai sair com alguém no dia 4. Quando tu termina o dia, a IA oferece um pin. No dia 4 tu conta como foi, e ela oferece concluir. Ela só oferece: nada começa nem termina sem o teu toque, e o que aparece é sempre um trecho teu, copiado da página.

Os pins abertos ficam no topo da lista de dias. Tocar num deles mostra as duas pontas, e dá pra concluir na mão, reabrir ou tirar. O que tu recusar não é oferecido de novo por 30 dias. Apagar o dia que concluiu um pin reabre ele, e apagar o dia onde ele começou leva ele junto.

Se o dia passou e tu não contou no que deu, a página em branco pergunta "Como foi?" por uma semana. Isso não faz pedido nenhum.

Só um dia terminado é lido. Num dia com sinal de perigo, ela não oferece nada.

## Pessoas

O ícone de pessoas, na lista de dias, mostra todo mundo que aparece no diário e quem é, com as palavras que tu usou. Tocar numa pessoa junta tudo que tu escreveu sobre ela, do primeiro dia ao último. Entra o parágrafo onde o nome ou o apelido dela aparece: um que só diz "ela" fica de fora.

Dá pra corrigir o nome e quem é. Dar pra uma pessoa o nome de outra junta as duas, e dá pra separar depois. A IA lê essa lista pra saber de quem tu tá falando, e a tua correção vale mais que o que ela entendeu.

## Reler um dia

O ícone das setas cruzadas, na lista de dias, abre o dia de exatamente uma semana, um mês ou um ano atrás, ou sorteia um: da semana passada, do mês passado, do ano passado ou de qualquer época. Na página sorteada, "Outro" sorteia de novo, sem repetir até acabar. Tudo no celular, sem IA.

## Ditado

Toca no microfone, embaixo da página de hoje. Na primeira vez, baixa os modelos de português e de
detecção de fala (~34 MB juntos; ~39 MB no armazenamento). Depois é só gravar, parar, conferir a
transcrição e adicionar ao fim da página. Dá pra gravar até cinco minutos por trecho.

Áudio e transcrição são processados no aparelho, sem conta, sem OpenRouter e sem salvar a gravação.
O app não corrige nem reescreve o que sai do modelo. O TinyASR inclui a própria pontuação e
capitalização e pode ouvir uma palavra diferente ou perder uma hesitação: revisa se precisar.
Só o texto que tu confirmar entra no diário e segue as regras normais dele.

## O que sai do celular

Nada, até ter uma chave do OpenRouter e um modelo na config. Depois, só em dois momentos: ao terminar o dia e ao tocar em "Mais fundo".

Vai o dia de hoje. Com poucas semanas de diário, vão também os dias antigos inteiros. Depois disso vão as anotações do caderno, e inteiros só os dias que ela escolher, no máximo quatro.

Terminar o dia é um pedido só: as perguntas, os pins e as anotações do caderno voltam juntos. Por isso vão também cada pin aberto com o parágrafo de onde ele saiu, os trechos que tu recusou nos últimos 30 dias, quem é quem (até 40 pessoas), e até oito dias que ainda precisam de anotação, como o de ontem se tu respondeu algo depois.

Quando o diário já não cabe inteiro, vem um pedido antes, pra escolher os dias antigos: ela precisa ler o caderno pra saber quais abrir. Se faltar anotação de algum dia, ela é feita antes disso.

Todo pedido proíbe provedor que coleta ou treina com o texto. Primeiro procura um que não guarda nada (`zdr`). Se o modelo não tem nenhum, aceita um que diz não coletar. Se nem isso, não manda.

O primeiro download do ditado só recebe os modelos públicos do GitHub, sem enviar nada do diário.
No OpenRouter, os ajustes buscam a lista de modelos e conferem a chave. A chave fica cifrada pelo Android Keystore, e nem ela nem o texto vão pra log nenhum.

## Sem Material

Nada de `material`, `material3` ou `material-icons`, nem puxado por outra biblioteca. O `ui-tooling` fica de fora por isso: ele traz o `material3` junto.
