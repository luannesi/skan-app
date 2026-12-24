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

Medição em fotos simuladas, com 4 páginas e 5 fontes de letra: com 3, 5 ou 7 fotos, a parte estragada da folha caiu a 0%. Com duas, sobrou de 0,8% a 1,6%, onde os dois reflexos se cruzam. Por isso o app sugere pelo menos três.

Supõe papel plano: folha muito curva pode ficar com emenda visível. Falta medir com fotos reais.
