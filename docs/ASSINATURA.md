# Assinatura

O Android só atualiza um app por cima do instalado se os dois tiverem a mesma chave. Por isso as versões
publicadas usam uma chave fixa, guardada por você e nos *secrets* do GitHub, nunca no repositório.

## Configurar (uma vez)

1. Use a chave que já assina o Skan: os arquivos `k.jks` e `segredo.txt` (a senha). Não crie outra.
2. Guarde o arquivo `.jks` e a senha em local seguro, com cópia. Sem eles, não há como atualizar o app instalado.
3. Gere o texto da chave: `base64 -w0 k.jks` (no macOS, `base64 -i k.jks`).
4. No GitHub, em Settings › Secrets and variables › Actions, crie:

| Secret | Valor |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | o texto do passo 3 |
| `SIGNING_STORE_PASSWORD` | a senha do arquivo |
| `SIGNING_KEY_ALIAS` | `k` |
| `SIGNING_KEY_PASSWORD` | a senha da chave (a mesma, se você não definiu outra) |

## O que muda para quem já instalou

Nada, desde que a chave seja a mesma de sempre. Com outra chave seria preciso desinstalar o app e perder o que só está no celular.

A versão de teste usa outra chave e outro identificador: instala ao lado da publicada e não a atualiza ([0008](adr/familia/0008-identidade-assinatura-e-versao-de-teste.md)).
