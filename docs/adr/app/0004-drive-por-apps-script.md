# 0004. Cópia no Google Drive por Apps Script do usuário

**Situação:** Aceita · **Data:** 23/12/2026

## Contexto

A API do Drive exigiria cadastro e verificação do app no Google e uma tela de login.

## Decisão

O app envia para um Apps Script que roda na conta do próprio usuário, protegido por uma chave gerada no celular. Vem desligada.

## Consequências

Não há servidor nem credencial nossa. A configuração tem cinco passos, por isso fica no modo Avançado. Os termos da API do Drive restringem backup de apps: confirmar com o Google antes de publicar.
