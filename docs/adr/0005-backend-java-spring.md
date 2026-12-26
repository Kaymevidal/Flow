# ADR-0005 — Backend em Java 21 e Spring Boot

**Estado:** Aceita (aprovada pelo responsável em 2026-12-26)

## Contexto
Não há código. O backend precisa de REST, segurança, transações e um servidor MCP.

## Problema
Escolher uma base com suporte a MCP, manutenção ativa e adequada ao portfólio.

## Alternativas consideradas
| Alternativa | Vantagens | Desvantagens |
|---|---|---|
| **Java 21 + Spring Boot 4.2** | Ecossistema integrado; SDK MCP em Java; tipagem forte | Consumo de memória e inicialização maiores; mais convenções |
| Kotlin + Spring Boot | Mais conciso; mesmo ecossistema | Mais uma linguagem e etapa de compilação |
| TypeScript + Node.js | Uma linguagem em todo o projeto | Estrutura, transações e segurança montadas com mais peças |

## Decisão
Recomenda-se Java 21 com a linha Spring Boot 4.2, compilado com Maven Wrapper.

Verificado em 2026-12-26: Boot 4.2 aceita Java 17 a 27. As linhas 3.5 e anteriores já estão sem suporte aberto, e a 4.0 encerra em 2026-12-31, então material antigo que cite Boot 3 não deve ser seguido.

## Consequências
- Versões das bibliotecas seguem o BOM do Spring Boot.
- O suporte aberto da linha 4.2 termina em 2027-12-31, o que pede atualização anual.
- Entidades JPA não devem ser usadas como modelo de domínio quando isso prender regras à persistência.
