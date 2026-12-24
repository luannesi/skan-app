# 0007. Texto das páginas

**Situação:** Aceita · **Data:** 24/12/2026

## Contexto

A busca só achava o nome do documento, e o PDF era uma imagem: não dava para procurar nem copiar nada.

## Decisão

- Depois de pronta, cada página é lida no próprio celular com o ML Kit, com o modelo dentro do app. A imagem não sai do aparelho para isso.
- O texto fica ao lado da página (`id_versão.txt`), com o lugar de cada palavra. Mudou o recorte ou o filtro, lê de novo.
- A leitura corre em uma fila separada e dá a vez ao preparo das páginas. Documentos antigos são lidos aos poucos, ao abrir o app.
- O PDF leva o texto por cima da imagem, invisível, com cada palavra no lugar e na largura dela.

## Consequências

O app cresce alguns megabytes. Letra de mão e papel muito amassado saem com erros. O PDF usa a codificação comum do português; letras de outros alfabetos viram interrogação na camada de texto.

O ML Kit envia estatísticas de uso ao Google por padrão; o serviço que as envia foi tirado do app. A mesma escolha vale no Klip (ADR 0004 dele).
