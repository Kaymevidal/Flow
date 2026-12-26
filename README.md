# Flow

Aplicação de produtividade e gerenciamento de tarefas: um ambiente persistente para organizar, planejar e executar atividades, com um agente pessoal que sugere e só altera dados com aprovação explícita.

> **Estado atual: fundação documental.** Ainda não há código, build, testes nem API. Tudo o que está descrito como funcionalidade é requisito, não implementação. Veja a [auditoria inicial](docs/AUDIT.md).

## Objetivo

- Manter tarefas e projetos na própria aplicação, e não em conversas com modelos de IA.
- Permitir que modelos diferentes, como ChatGPT e Claude, trabalhem sobre o mesmo contexto autorizado.
- Servir como portfólio público de arquitetura e engenharia de software.

## Funcionalidades

| Funcionalidade | Estado |
|---|---|
| Tarefas, projetos, prioridades, prazos e andamento | Requisito confirmado, não implementado |
| Agente pessoal de planejamento, por texto e áudio | Requisito confirmado, não implementado |
| Aprovação humana antes de qualquer alteração feita por agente | Regra confirmada, não implementada |
| Integração com ChatGPT e Claude via MCP | Requisito confirmado, não implementado |
| Desenvolvimento assistido por múltiplos agentes | Evolução futura |

## Tecnologias

Nenhuma stack foi aprovada ou instalada no projeto. A proposta em avaliação é Java 21 com Spring Boot, React com TypeScript e PostgreSQL, em um monólito modular. Detalhes em [STACK](docs/STACK.md).

## Documentação

| Para entender | Leia |
|---|---|
| O produto | [Visão geral](docs/PROJECT_OVERVIEW.md) · [Requisitos](docs/REQUIREMENTS.md) · [Roadmap](docs/ROADMAP.md) |
| A arquitetura | [Arquitetura](docs/ARCHITECTURE.md) · [Estrutura](docs/PROJECT_STRUCTURE.md) · [Decisões e pendências](docs/DECISIONS.md) |
| As tecnologias | [Stack](docs/STACK.md) · [Dependências](docs/DEPENDENCIES.md) |
| Os contratos | [API](docs/API.md) · [MCP](docs/MCP.md) |
| A IA | [Agentes](docs/AI_AGENTS.md) · [Orquestração](docs/ORCHESTRATION.md) |
| A engenharia | [Segurança](docs/SECURITY.md) · [Testes](docs/TESTING.md) · [Desenvolvimento](docs/DEVELOPMENT.md) |
| O ponto de partida | [Auditoria inicial](docs/AUDIT.md) |

## Licença

Ainda não definida ([PD-13](docs/DECISIONS.md#pd-13)). Sem licença, o código publicado não concede direitos de uso a terceiros.
