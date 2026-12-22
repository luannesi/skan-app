# ScanCam

App Android (Java nativo, sem bibliotecas externas) que digitaliza documentos com a câmera e guarda tudo só no celular. Não pede acesso à internet.

## Funções (v0.1)
- Câmera com detecção das bordas ao vivo e captura automática quando a folha está parada; modo manual, luz e disparo pelo botão de volume.
- Correção de perspectiva, com ajuste manual dos cantos e lupa.
- Várias páginas por documento: adicionar, reordenar (arrastar), girar, excluir com desfazer.
- Filtros: original, cor, cinza e preto e branco, com remoção de sombras.
- Importação de imagens da galeria.
- Compartilhamento em PDF ou JPG.

## Estrutura
| Arquivo | Papel |
|---|---|
| `Visao.java` | Detecção de bordas e filtros, em Java puro (testável no computador) |
| `Pdf.java` | PDF com JPEG embutido, sem recompressão, em Java puro |
| `Motor.java` | Fila única: importa, corrige a perspectiva, filtra e grava |
| `Arquivo.java` | Biblioteca: uma pasta por documento com `doc.json`, originais e páginas prontas |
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
javac -encoding utf8 -d /tmp/cls src/br/luan/scancam/{Visao,Pdf}.java testes/TesteVisao.java
java -cp /tmp/cls TesteVisao /tmp/fotos /tmp/saida
```
Gera 60 fotos sintéticas com gabarito e mede o erro dos cantos. Referência da v0.1: 108 de 120 detecções certas; as falhas são folha escura em mesa escura e cartão da mesma cor da mesa.

## Convenções
- [Conventional Commits](https://www.conventionalcommits.org/pt-br/v1.0.0/), um assunto por commit; `CHANGELOG.md` e `versionCode` atualizados e tag `vX.Y.Z` a cada versão.
- Segredos e documentos digitalizados nunca entram no repositório.
