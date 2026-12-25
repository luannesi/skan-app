# Changelog

Formato baseado em [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/).

## [0.8.2] - 2026-12-25

### Alterado
- O nome do app não tem mais "teste".

## [0.8.1] - 2026-12-24

### Alterado
- Nome sugerido para o repositório de dados: `skan-data`.

## [0.8.0] - 2026-12-24

### Adicionado
- **Cópia no GitHub**, desligada por padrão: os documentos vão como PDF ou JPG para um repositório privado seu.

## [0.7.2] - 2026-12-24

### Alterado
- Novo símbolo do widget: `scan-line`.

## [0.7.1] - 2026-12-24

### Corrigido
- **Vários itens:** fotos e folhas próximas ou encostadas agora são separadas, também quando são muitas. Antes, viravam um bloco só ou ficavam de fora.

## [0.7.0] - 2026-12-24

### Adicionado
- **Enviar para:** compartilhar mostra primeiro os apps da família instalados. O texto reconhecido vai para os que não abrem PDF nem imagem.
- Imagens mandadas por outro app viram um documento.

## [0.6.0] - 2026-12-24

### Adicionado
- **Texto dos documentos:** cada página é lida no próprio celular, sem internet. Os documentos que já existiam são lidos aos poucos.
- A busca acha o que está escrito nas páginas e mostra o trecho.
- O PDF permite buscar e copiar o texto em qualquer leitor.
- Ver e copiar o texto de uma página ou do documento inteiro, no Minimal e no Pro.

## [0.5.0] - 2026-12-23

### Adicionado
- Widget **Digitalizar**: um toque abre direto a câmera.
- Com **Sem reflexo** ligado, escolher imagens da galeria pela câmera também junta as fotos.

### Alterado
- A tela inicial tem o mesmo desenho em todos os apps da família: busca no topo, lista no meio e dois botões no fim ([ADR 0004](docs/adr/familia/0004-tres-modos-de-uso.md)).
- Importar da galeria pela tela inicial fica no Pro. No Minimal, o botão continua na câmera.
- Pro: o filtro Favoritos aparece sempre.

## [0.4.0] - 2026-12-23

### Adicionado
- **Sem reflexo:** tire quantas fotos quiser da mesma folha, mudando um pouco o ângulo, e o app junta tudo em uma página sem brilho. Funciona pela câmera e com imagens da galeria, no Minimal e no Pro.

### Alterado
- Modos com nomes novos: **Zen**, **Minimal** e **Pro**. Cada um tem agora uma estrutura própria, igual em todos os apps da família ([ADR 0004](docs/adr/familia/0004-tres-modos-de-uso.md)).
- Zen: o último documento em foco e o botão de digitalizar.
- PDF, JPG e cópia no Drive saem com nome no padrão do guia: `2026-12-23_contrato-de-locacao_v01.pdf`. A versão sobe quando as páginas mudam.
- Arquivos do repositório renomeados pelo guia de nomenclatura, com conferência na CI ([ADR 0012](docs/adr/familia/0012-especificacoes-e-nomes.md)).

## [0.3.0] - 2026-12-23

### Adicionado
- Três modos de uso: **Ultra minimalista**, **Minimalista** e **Avançado**.
- Em "Vários itens", dá para fotografar várias mesas seguidas e revisar todas no fim.
- Tema claro ou escuro escolhido no app, além do tema do sistema.

### Alterado
- Reescrito em Kotlin e Jetpack Compose. Documentos, ajustes e cópia no Drive continuam os mesmos.
- Mesma base dos outros apps da família: tema, componentes, ícones Lucide em linha e tela **Ajustes** ([ADRs](docs/adr/familia/README.md)).
- Ícone novo do app.
- Quem já usava o app começa no modo Avançado, com tudo o que tinha.

## [0.2.1] - 2026-12-22

### Alterado
- O app passa a se chamar **Skan** (antes, ScanCam), no padrão de nomes da família. O identificador interno `br.luan.scancam` não muda, então a atualização entra por cima e mantém os documentos.
- A pasta sugerida ao configurar o Google Drive passa a ser "Skan". Quem já configurou continua usando a mesma pasta.

## [0.2.0] - 2026-12-22

### Adicionado
- Escaneamento de vários itens na mesma foto, pela câmera ou pela galeria, com revisão antes de separar.
- Pastas, etiquetas, favoritos, busca por nome, pasta e etiqueta, e lixeira de 30 dias.
- Salvar PDF no celular e imprimir.
- Cópia opcional no Google Drive, em subpastas por data. O app passa a pedir acesso à internet por causa dela.

### Limitações conhecidas
- Itens encostados podem ser lidos como um só; folha branca em mesa quase branca pode ser cortada no texto. Ambos se corrigem na revisão.
- A restauração a partir do Drive ainda não existe; o índice necessário já é enviado.

## [0.1.0] - 2026-12-22

### Adicionado
- Captura com detecção de bordas ao vivo, disparo automático e correção de perspectiva.
- Documentos com várias páginas, reordenação, giro, recorte manual e exclusão com desfazer.
- Filtros original, cor, cinza e preto e branco, com remoção de sombras.
- Importação da galeria e compartilhamento em PDF ou JPG.

### Limitações conhecidas
- A detecção falha quando a folha tem quase a mesma cor da mesa; use o recorte manual.
