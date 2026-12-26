# ADR-0001 — Aprovação humana obrigatória para alterações feitas por agentes

**Estado:** Aceita (regra expressa na definição do projeto; registrada em 2026-12-26)

## Contexto
O agente pessoal e os modelos conectados por MCP terão acesso aos dados persistentes do usuário.

## Problema
Modelos erram e podem ser induzidos por conteúdo malicioso. Uma alteração indevida atinge dados reais.

## Alternativas consideradas
- Autonomia total: rápida, sem controle.
- Aprovação só para exclusões: deixa prazos e tarefas expostos.
- Aprovação para toda alteração.

## Decisão
Toda alteração originada por agente, inclusive via MCP, exige: apresentar a alteração, explicar o motivo, informar os impactos, obter aprovação explícita e só então executar. Exclusões recebem atenção especial. Consultar, planejar e sugerir são livres.

## Consequências
- O sistema precisa distinguir pessoa e agente em cada operação.
- O uso do agente tem mais uma etapa, por escolha.
- O mecanismo é tratado no [ADR-0008](0008-aprovacao-fora-do-canal-do-modelo.md), ainda proposto.
- Interpretação adotada: ações feitas pela própria pessoa na interface não passam por proposta, pois já são sua decisão.
