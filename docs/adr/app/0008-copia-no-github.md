# 0008. Cópia dos documentos no GitHub

**Situação:** Aceita · **Data:** 24/12/2026

## Contexto

A cópia no Google Drive exige cinco passos ([0004](0004-drive-por-apps-script.md)). A família passou a ter uma cópia comum no GitHub ([ADR 0015 da família](../familia/0015-copia-no-github.md)).

## Decisão

Cada documento vai em `documentos/`, como PDF pesquisável, ou JPG se for uma foto só. Um índice guarda títulos, pastas e etiquetas. A do Drive continua como alternativa.

## Consequências

Vai o resultado, e não as fotos originais: não dá para refazer o recorte a partir da cópia. O repositório cresce a cada versão, porque o GitHub guarda todas.
