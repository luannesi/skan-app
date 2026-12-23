# 0001. Detecção em Kotlin puro, sem biblioteca externa

**Situação:** Aceita · **Data:** 23/12/2026

## Contexto

O app precisa achar as bordas da folha ao vivo e separar vários itens de uma foto. OpenCV e o leitor de documentos do Google resolvem parte disso, mas o primeiro aumenta muito o pacote e o segundo depende do Google Play e não separa vários itens.

## Decisão

Manter os algoritmos próprios (transformada de Hough, modelo de cor da mesa e ajuste por gradiente) no módulo `visao`, em Kotlin puro. A migração do Java foi conferida em 90 fotos sintéticas, com cantos e filtros idênticos.

## Consequências

O app fica pequeno e funciona sem internet nem serviços do Google. Em troca, melhorar a detecção é trabalho nosso; os testes têm um mínimo de acertos, para uma mudança não piorar o resultado sem ninguém ver.
