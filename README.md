# Flow

Aplicação de produtividade e gerenciamento de tarefas: um ambiente persistente para organizar, planejar e executar atividades, com um agente pessoal que sugere e só altera dados com aprovação explícita.

> **Estado atual: tarefas básicas pelo navegador.** Há login, tarefas pendentes e concluídas, prazo e prioridade, em desktop e celular. A conta é criada por um comando local, e há scripts de backup e restauração. Por enquanto, a interface só atende na própria máquina.

## Objetivo

- Manter tarefas e projetos na própria aplicação, e não em conversas com modelos de IA.
- Permitir que modelos diferentes, como ChatGPT e Claude, trabalhem sobre o mesmo contexto autorizado.
- Servir como portfólio público de arquitetura e engenharia de software.

## Funcionalidades

| Funcionalidade | Estado |
|---|---|
| Criar, listar, consultar, editar, concluir e reabrir tarefas, com prazo e prioridade | Implementado |
| Excluir tarefas, projetos, agrupamentos e duração estimada | Requisito confirmado, não implementado |
| Agente pessoal de planejamento, por texto e áudio | Requisito confirmado, não implementado |
| Aprovação humana antes de qualquer alteração feita por agente | Regra confirmada, não implementada |
| Integração com ChatGPT e Claude via MCP | Requisito confirmado, não implementado |
| Desenvolvimento assistido por múltiplos agentes | Evolução futura |

## Tecnologias

- **Em uso:** Java 21, Spring Boot 4.2, Spring Security, Spring Session, PostgreSQL 18, Flyway, Maven, JUnit, Testcontainers e Docker Compose, em um monólito modular; React, TypeScript, Tailwind CSS e Vite na interface.
- **Planejado:** integração MCP.

Detalhes em [STACK](docs/STACK.md).

## Como executar

Requer JDK 21, Docker com Compose e [Node.js 24](docs/DEVELOPMENT.md#nodejs).

```bash
cp infra/.env.example infra/.env      # depois defina FLOW_DATABASE_PASSWORD
docker compose -f infra/compose.yaml up -d --wait
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Em outro terminal, a partir da raiz:

```bash
cd frontend
npm ci
npm run build && npm run preview
```

Abra <http://localhost:5173>. Para criar a conta, veja [Operação](docs/OPERATION.md). Testes e demais comandos em [Desenvolvimento](docs/DEVELOPMENT.md).

## Documentação

| Para entender | Leia |
|---|---|
| O produto | [Visão geral](docs/PROJECT_OVERVIEW.md) · [Requisitos](docs/REQUIREMENTS.md) · [Roadmap](docs/ROADMAP.md) |
| A arquitetura | [Arquitetura](docs/ARCHITECTURE.md) · [Estrutura](docs/PROJECT_STRUCTURE.md) · [Decisões e pendências](docs/DECISIONS.md) |
| As tecnologias | [Stack](docs/STACK.md) · [Dependências](docs/DEPENDENCIES.md) |
| Os contratos | [API](docs/API.md) · [MCP](docs/MCP.md) |
| A IA | [Agentes](docs/AI_AGENTS.md) · [Orquestração](docs/ORCHESTRATION.md) |
| A engenharia | [Segurança](docs/SECURITY.md) · [Testes](docs/TESTING.md) · [Desenvolvimento](docs/DEVELOPMENT.md) · [Operação](docs/OPERATION.md) |
| O ponto de partida | [Auditoria inicial](docs/AUDIT.md) |

## Licença

Ainda não definida ([PD-13](docs/DECISIONS.md#pd-13)). Sem licença, o código publicado não concede direitos de uso a terceiros.
