# 0002. Um documento é uma pasta, com o original guardado

**Situação:** Aceita · **Data:** 23/12/2026

## Contexto

Recorte, giro e filtro são ajustados depois da foto, e o app já tem documentos gravados por versões anteriores.

## Decisão

Cada documento é uma pasta em `files/docs`, com `doc.json`, a foto original de cada página e a página pronta. O formato e o identificador `br.luan.scancam` são os mesmos das versões em Java. Não há banco de dados.

## Consequências

Todo ajuste parte do original, sem perda. Ocupa mais espaço que guardar só o resultado. Mudar o formato exige continuar lendo o antigo, e há teste para isso.
