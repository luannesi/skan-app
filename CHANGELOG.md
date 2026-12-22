# Changelog

Formato baseado em [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/).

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
