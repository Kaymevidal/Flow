# ADR-0002 — REST e MCP compartilham os mesmos casos de uso

**Estado:** Aceita (requisito expresso na definição do projeto; registrada em 2026-12-26)

## Contexto
O Flow será acessado por uma interface própria (REST) e por modelos de IA (MCP).

## Problema
Regras implementadas em cada canal divergem com o tempo, e a divergência em autorização vira falha de segurança.

## Alternativas consideradas
- Lógica em cada canal: simples no início, duplicada depois.
- MCP como cliente HTTP da API REST: reaproveita regras, mas adiciona rede e acopla os contratos.
- Dois adaptadores sobre a mesma camada de aplicação.

## Decisão
REST e MCP são adaptadores de entrada. Regras, validações de negócio e autorização ficam nos casos de uso.

## Consequências
- Os adaptadores só traduzem formato, identidade e erros.
- Ferramentas MCP não precisam espelhar endpoints um a um.
- Um teste de arquitetura deve impedir que adaptadores acessem a persistência diretamente.
