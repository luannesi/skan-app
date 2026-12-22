# ScanCam

App Android (Java nativo, sem bibliotecas externas) que digitaliza documentos com a câmera e guarda tudo no celular. A internet só é usada pela cópia no Google Drive, que vem desligada.

## Funções (v0.2)
- Câmera com detecção das bordas ao vivo e captura automática quando a folha está parada; modo manual, luz e disparo pelo botão de volume.
- Correção de perspectiva, com ajuste manual dos cantos e lupa.
- Várias páginas por documento: adicionar, reordenar (arrastar), girar, excluir com desfazer.
- Filtros: original, cor, cinza e preto e branco, com remoção de sombras.
- Importação de imagens da galeria.
- **Vários itens:** uma foto da mesa com várias folhas ou fotos vira uma imagem por item, com tela de revisão.
- Pastas, etiquetas, favoritos, busca e lixeira de 30 dias.
- Compartilhamento em PDF ou JPG, PDF salvo no celular e impressão.
- Cópia no Google Drive em subpastas por data (opcional).

## Vários itens: como funciona
1. Modela a cor da mesa, com variação suave de luz, a partir da borda da foto.
2. Separa as manchas que diferem da mesa ou têm contorno mais forte que a textura dela, em três leituras.
3. Ajusta um quadrilátero a cada mancha e confere se os lados têm borda real; manchas de itens encostados são divididas uma a uma.
4. Descarta repetidos e numera em ordem de leitura.
5. Cada item vira um original próprio, com 5% de folga para reajuste. Fotografias ficam sem filtro; papel recebe o filtro de cor.

## Cópia no Google Drive
O app envia para um Apps Script do próprio usuário (`assets/drive.gs`), protegido por uma chave gerada no aparelho. O app cria a chave, copia o código pronto e guia a implantação. Os termos da API do Drive restringem backup de apps; confirme com o Google antes de publicar este app.

## Estrutura
| Arquivo | Papel |
|---|---|
| `Visao.java` | Detecção de bordas e filtros, em Java puro (testável no computador) |
| `Pdf.java` | PDF com JPEG embutido, sem recompressão, em Java puro |
| `Motor.java` | Fila única: importa, corrige a perspectiva, filtra e grava |
| `Arquivo.java` | Biblioteca: uma pasta por documento com `doc.json`, originais e páginas prontas |
| `Area.java`, `Varios.java` | Ajuste de cantos com lupa e revisão de vários itens |
| `Nuvem.java`, `NuvemJob.java`, `Drive.java` | Cópia no Google Drive |
| `Exportar.java` | PDF e JPG para compartilhar, salvar, imprimir e copiar |
| `Captura.java` | Câmera (camera2) e captura automática |
| `Main`, `Documento`, `Folha`, `Cantos` | Telas |
| `Provedor.java` | Entrega os arquivos exportados a outros apps, somente leitura |

O original é sempre mantido: recorte, giro e filtro podem ser refeitos sem perda.

## Compilar
Requer JDK 8+, `aapt`, `zipalign`, `apksigner`, `dalvik-exchange` e `android.jar` (API 23). No Ubuntu 24.04: `apt install aapt zipalign apksigner dalvik-exchange libandroid-23-java`.
Crie `segredo.txt` com a senha da chave e rode `bash build.sh`; o APK sai em `entrega/`. A chave `k.jks` é criada na primeira execução.
**Guarde `k.jks` e `segredo.txt` em local seguro, fora do Git.** Sem a mesma chave, só dá para atualizar o app desinstalando, o que apaga os documentos.

## Testes
```
python3 testes/gerar_fotos.py /tmp/fotos
javac -encoding utf8 -d /tmp/cls src/br/luan/scancam/{Visao,Pdf}.java testes/*.java
java -cp /tmp/cls TesteVisao /tmp/fotos /tmp/saida
python3 testes/gerar_mesas.py /tmp/mesas
java -cp /tmp/cls TesteVarios /tmp/mesas /tmp/saida_mesas
node testes/teste_drive.js
```
Gera 60 fotos sintéticas com gabarito e mede o erro dos cantos. Vários itens: 142 de 155 itens certos em 30 mesas simuladas. Uma folha: 108 de 120 detecções certas; as falhas são folha escura em mesa escura e cartão da mesma cor da mesa.

## Convenções
- [Conventional Commits](https://www.conventionalcommits.org/pt-br/v1.0.0/), um assunto por commit; `CHANGELOG.md` e `versionCode` atualizados e tag `vX.Y.Z` a cada versão.
- Segredos e documentos digitalizados nunca entram no repositório.
