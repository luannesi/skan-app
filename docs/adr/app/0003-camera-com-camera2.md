# 0003. Câmera com camera2

**Situação:** Aceita · **Data:** 23/12/2026

## Contexto

O CameraX é o caminho mais comum hoje, mas a versão em Java já usava camera2 com prévia, foto grande, luz e captura automática.

## Decisão

Manter o camera2 em uma classe só (`camera/Camera.kt`), separada da tela e da decisão de quando fotografar.

## Consequências

Nenhuma dependência a mais. Se aparecer problema em algum aparelho, a troca por CameraX fica limitada a essa classe.
