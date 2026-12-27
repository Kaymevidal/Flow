# Flow

Aplicação de produtividade e gerenciamento de tarefas: um ambiente persistente para organizar, planejar e executar atividades, com um agente pessoal que sugere e só altera dados com aprovação explícita.

> **Estado atual: tarefas básicas pela API.** Há login, sessão, auditoria e gerenciamento de tarefas por HTTP. A conta é criada por um comando local, e há scripts de backup e restauração. Ainda não há interface.

## Objetivo

- Manter tarefas e projetos na própria aplicação, e não em conversas com modelos de IA.
- Permitir que modelos diferentes, como ChatGPT e Claude, trabalhem sobre o mesmo contexto autorizado.
- Servir como portfólio público de arquitetura e engenharia de software.

## Funcionalidades

| Funcionalidade | Estado |
|---|---|
| Criar, listar, consultar, editar, concluir e reabrir tarefas, com prazo e prioridade | Implementado na API |
| Excluir tarefas, projetos, agrupamentos e duração estimada | Requisito confirmado, não implementado |
| Agente pessoal de planejamento, por texto e áudio | Requisito confirmado, não implementado |
| Aprovação humana antes de qualquer alteração feita por agente | Regra confirmada, não implementada |
| Integração com ChatGPT e Claude via MCP | Requisito confirmado, não implementado |
| Desenvolvimento assistido por múltiplos agentes | Evolução futura |

## Tecnologias

- **Em uso:** Java 21, Spring Boot 4.2, Spring Security, Spring Session, PostgreSQL 18, Flyway, Maven, JUnit, Testcontainers e Docker Compose, em um monólito modular.
- **Planejado:** interface em React com TypeScript e integração MCP.

Detalhes em [STACK](docs/STACK.md).

## Como executar

Requer JDK 21 e Docker com Compose.

```bash
cp infra/.env.example infra/.env      # depois defina FLOW_DATABASE_PASSWORD
docker compose -f infra/compose.yaml up -d --wait
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Em outro terminal:

```bash
curl http://127.0.0.1:8080/health/readiness
```

Para criar a conta e entrar, veja [Operação](docs/OPERATION.md). Testes e demais comandos em [Desenvolvimento](docs/DEVELOPMENT.md).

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
