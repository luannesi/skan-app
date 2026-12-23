# 0006. Várias fotos da mesma folha contra reflexo

**Situação:** Aceito · **Data:** 23/12/2026

## Contexto

Em papel brilhante, foto impressa ou documento plastificado, o reflexo apaga parte do texto. Filtro nenhum recupera o que a foto não tem.

## Decisão

A pessoa tira várias fotos da mesma folha, mudando um pouco o ângulo, e o app junta em uma página (`visao/Reflexo.kt`):

1. Acha a folha em cada foto e endireita uma versão pequena.
2. Alinha as fotos pelo conteúdo, com correlação normalizada em blocos e uma homografia robusta. Foto que não combina fica de fora.
3. Usa como base a foto com menos brilho e busca nas outras só as regiões com reflexo.
4. Mistura em tamanho cheio, uma foto por vez, para aceitar qualquer quantidade sem estourar a memória.

Se as fotos não combinarem, fica a primeira. O resultado vira o original da página, com folga para reajustar o corte; as fotos avulsas são apagadas.

## Consequências

Três fotos costumam bastar; com duas, os reflexos podem se encontrar. Supõe papel plano: folha muito curva pode ficar com emenda visível. Os testes usam fotos simuladas, então falta medir com fotos reais.
