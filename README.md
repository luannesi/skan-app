# Skan

Digitaliza documentos com a câmera e guarda tudo no celular. App Android em Kotlin e Jetpack Compose, da mesma família de Klip, Nyte, Lyst e Tawk.

## O que faz

- Acha as bordas da folha ao vivo e fotografa sozinho quando ela está parada, página após página.
- **Vários itens:** uma foto da mesa com várias folhas ou fotografias vira uma imagem por item. Dá para fotografar várias mesas seguidas e revisar tudo no fim.
- **Sem reflexo:** junta quantas fotos você quiser da mesma folha, tiradas de ângulos um pouco diferentes, em uma página sem brilho.
- Corrige a perspectiva, tira as sombras e aplica filtro de cor, cinza ou preto e branco.
- **Lê o texto das páginas** no próprio celular: a busca acha o que está escrito, dá para copiar, e o PDF sai pesquisável.
- Compartilha em PDF ou JPG.
- Copia para uma pasta sua do Google Drive, se você ligar.

O original é sempre mantido: recorte, giro e filtro podem ser refeitos sem perda.

## Modos de uso

Instalação nova começa no **Minimal**. A troca fica em Ajustes e não apaga nada.

| | Zen | Minimal | Pro |
|---|---|---|---|
| Tela inicial | O último documento | Busca e documentos por dia | Mais favoritos e pastas |
| Botões | Digitalizar | Vários itens e Digitalizar | Vários itens e Digitalizar |
| No topo | Ajustes | Ajustes | Importar da galeria e Ajustes |
| Câmera | Uma folha por vez | Sem reflexo e galeria | Mais disparo manual |
| Documento | Recorte e PDF | Filtros de imagem, JPG e ordem das páginas | Etiquetas, impressão, salvar no celular e cópia no Google Drive |

O widget **Digitalizar** funciona em todos os modos.

## Vários itens: como funciona

1. Modela a cor da mesa, com variação suave de luz, a partir da borda da foto.
2. Separa as manchas que diferem da mesa ou têm contorno mais forte que a textura dela, em três leituras.
3. Ajusta um quadrilátero a cada mancha e confere se os lados têm borda real; itens encostados são cortados nas emendas, as bordas ou vãos que atravessam o bloco de ponta a ponta.
4. Descarta repetidos e numera em ordem de leitura.
5. Cada item vira um original próprio, com 5% de folga para reajuste. Fotografias ficam sem filtro; papel recebe o de cor.

## Estrutura

| Pasta | Papel |
|---|---|
| `visao` | Detecção de bordas, filtros e PDF, em Kotlin puro. Os testes usam fotos sintéticas com os cantos conhecidos |
| `app` | Documentos (`Biblioteca`), preparo das páginas (`Motor`, `Fotos`), câmera, cópia no Drive (`Nuvem`) e telas (`ui`) |
| `familia` | Base comum dos cinco apps: tema, componentes, ícones e Ajustes |

## Medir a detecção

Os testes conferem uma amostra. Para gerar o conjunto inteiro (60 folhas e 30 mesas, com gabarito):

```bash
python3 visao/ferramentas/gerar-fotos.py /tmp/fotos
python3 visao/ferramentas/gerar-mesas.py /tmp/mesas
node ferramentas/testar-drive.js   # confere o script do Google Drive
```

Na última medição: 108 de 120 detecções de folha certas e 142 de 155 itens certos. As falhas são folha escura em mesa escura e cartão da mesma cor da mesa. São imagens simuladas: fotos reais podem dar outro resultado.

## Desenvolvimento

JDK 21 e Android SDK. Kotlin e Jetpack Compose, com a mesma base dos outros apps da família.

```bash
./gradlew ktlintCheck testDebugUnitTest   # estilo e testes; imagens das telas em app/build/screenshots
./gradlew :app:assemblePrevia              # versão de teste, que instala ao lado da normal
```

Para testar no celular sem compilar, baixe o APK em *Releases* › **Versão de teste**.

## Documentação

- [Decisões da família](docs/adr/familia/README.md) e [decisões deste app](docs/adr/app/README.md)
- [CONTRIBUTING.md](CONTRIBUTING.md): fluxo, commits, telas novas e base comum
- [situacao-projeto.md](situacao-projeto.md): situação e pendências
- [CHANGELOG.md](CHANGELOG.md): o que mudou em cada versão
- [docs/assinatura-apk.md](docs/assinatura-apk.md): chave de assinatura e publicação

## Autoria

Luan Nesi, com o Claude (Anthropic) como coautor.
