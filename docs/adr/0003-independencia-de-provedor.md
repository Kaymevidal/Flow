# ADR-0003 — Independência de provedor de IA

**Estado:** Aceita (requisito expresso na definição do projeto; registrada em 2026-12-26)

## Contexto
O Flow deve trabalhar com diferentes modelos. O gateway FreeLLMAPI é usado apenas para experimentação.

## Problema
Prender o núcleo ao SDK de um provedor torna caro trocar de modelo, preço ou política de dados.

## Alternativas consideradas
- SDK de um provedor direto nos casos de uso.
- FreeLLMAPI como dependência obrigatória: o próprio projeto se declara para experimentação pessoal, não produção.
- Porta própria, com adaptadores.

## Decisão
O núcleo depende de uma porta do Flow. Provedores e gateways, inclusive o FreeLLMAPI, são adaptadores opcionais. O gerenciamento de tarefas funciona sem nenhum provedor configurado.

## Consequências
- Tipos de SDK não aparecem em domínio nem aplicação.
- Capacidades variam entre modelos; o adaptador as declara e o fallback só ocorre quando são compatíveis.
- A biblioteca usada nos adaptadores continua em aberto. Veja [STACK](../STACK.md#acesso-a-modelos).
