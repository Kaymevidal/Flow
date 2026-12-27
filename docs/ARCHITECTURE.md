# Arquitetura

**Situação:** o monólito modular está aprovado ([ADR-0004](adr/0004-monolito-modular.md)), assim como as regras dos ADRs [0001](adr/0001-aprovacao-humana-obrigatoria.md), [0002](adr/0002-casos-de-uso-compartilhados.md) e [0003](adr/0003-independencia-de-provedor.md). Os módulos `identity`, `audit` e `tasks` existem; os demais são o destino planejado.

## O que existe hoje

| Módulo | Implementado |
|---|---|
| `identity` | Conta, login, limite de tentativas, sessão, `CurrentUser` e `AccountCommands`, os comandos locais de conta |
| `audit` | `AuditTrail`, só com acréscimo e na transação de quem chama |
| `tasks` | Criar, listar, consultar, editar, concluir e reabrir |

O que fica direto no pacote do módulo é sua interface pública. O pacote raiz contém a partida e o que liga os módulos:

| Classe | Responsabilidade |
|---|---|
| `FlowApplication` | Ponto de entrada: o servidor ou, sem servidor web, um comando de conta |
| `RequiredDatabaseSettings` | Interrompe a partida se faltar configuração do banco |
| `TimeConfiguration` | Relógio injetável, na precisão do PostgreSQL |
| `JsonConfiguration` | Recusa valores JSON do tipo errado |
| `IdentityAuditListener` | Registra na auditoria os eventos de `identity`, sem que um módulo conheça o outro |

Camadas, dependências e ausência de ciclos são verificadas por `ArchitectureTest`. O restante deste documento descreve também o destino, não só o estado atual.

## Visão geral

Monólito modular ([ADR-0004](adr/0004-monolito-modular.md)), com canais de entrada finos sobre uma única camada de aplicação.

```mermaid
flowchart TB
    UI[Interface web] --> REST[Adaptador REST]
    LLM[ChatGPT / Claude] --> MCP[Adaptador MCP]
    REST --> APP[Casos de uso dos módulos]
    MCP --> APP
    APP --> DOM[Domínio]
    APP --> PORTS[Portas de saída]
    DB[Adaptador PostgreSQL] -. implementa .-> PORTS
    AI[Adaptadores de modelos] -. implementa .-> PORTS
```

## Módulos

| Módulo | Responsabilidade | Não faz | Etapa |
|---|---|---|---|
| `identity` | Autenticação; identidade e escopos de pessoas e agentes | Regras de tarefas | 2 |
| `audit` | Registro de operações, só com acréscimo | Logs técnicos | 2 |
| `tasks` | Tarefas, projetos e agrupamentos | Chamar IA | 2 |
| `approvals` | Propostas, aprovação, expiração e disparo da execução | Conhecer os detalhes de cada alteração | 4 |
| `planning` | Disponibilidade, conflitos e montagem do dia com regras determinísticas | Alterar tarefas | 5 |
| `ai` | Porta de modelos, roteamento, limites, uso e custo | Regras de produtividade | 5 |
| `assistant` | Agente pessoal: conversa, contexto e geração de propostas | Gravar em tarefas | 5 |
| `memory` | Memória contextual, revisão e remoção | Guardar conversas inteiras | 6 |
| `devagents` | Orquestração de agentes de desenvolvimento | Acessar tarefas pessoais por padrão | 7 |

### Dos contextos avaliados aos módulos

- **Projetos e organização** ficam em `tasks`: mudam juntos e compartilham invariantes.
- **Núcleo de agentes, orquestração e desenvolvimento assistido** começam juntos em `devagents`. Um núcleo comum com `assistant` só se justifica se surgir duplicação real; hoje os dois compartilham apenas a porta `ai`.
- **Segurança** é `identity` mais verificações em cada caso de uso.
- **Persistência, APIs, MCP e integrações** são adaptadores, não módulos de negócio.

## Camadas de cada módulo

| Camada | Contém | Pode depender de |
|---|---|---|
| `domain` | Entidades, valores e regras | Nada externo |
| `application` | Casos de uso, portas, transações, autorização | `domain` e interfaces públicas de outros módulos |
| `adapter` | REST, MCP, persistência, clientes externos | `application` |

As dependências apontam para dentro: a aplicação define a porta, o adaptador a implementa. Portas existem para fronteiras reais (banco, modelos, relógio), não para toda classe.

## Dependências permitidas

| Módulo | Pode usar a interface pública de |
|---|---|
| `identity`, `audit`, `ai` | nenhum |
| `approvals` | `identity`, `audit` |
| `tasks` | `approvals`, `identity`, `audit` |
| `memory` | `approvals`, `identity`, `audit` |
| `planning` | `tasks`, `identity` |
| `assistant` | `tasks`, `planning`, `memory`, `approvals`, `ai`, `identity`, `audit` |
| `devagents` | `approvals`, `ai`, `identity`, `audit` |

O grafo não tem ciclos. `approvals` não conhece `tasks`: define o contrato "executor de operação aprovada", e `tasks` o implementa. Assim, novos tipos de alteração não exigem mudar `approvals`.

## Contratos entre módulos

| Contrato | Definido por | Usado por | Essência |
|---|---|---|---|
| Consulta de tarefas | `tasks` | `planning`, `assistant`, MCP | Leitura com o escopo do solicitante |
| Criação de proposta | `approvals` | `assistant`, MCP | Operação, alvo, versão do alvo, motivo, impactos |
| Executor de operação aprovada | `approvals` | implementado por `tasks`, `memory` | Valida e aplica exatamente o aprovado |
| Registro de auditoria | `audit` | todos que alteram dados | Quem, o quê, quando, por qual canal, resultado |
| Modelo de linguagem | `ai` | `assistant`, `devagents` | Mensagens, ferramentas, limites, resposta ou fluxo |

São chamadas em processo. Um barramento de eventos não se justifica agora; eventos internos podem ser adotados quando uma reação puder falhar sem desfazer a operação principal.

## Fluxos principais

### Alteração feita pela pessoa

Interface → REST → caso de uso de `tasks` → domínio → banco e auditoria. Não gera proposta.

### Alteração sugerida por agente

```mermaid
sequenceDiagram
    actor P as Pessoa
    participant M as Modelo ou agente
    participant F as Flow
    M->>F: consulta contexto autorizado
    F-->>M: dados e versões
    M->>F: propõe alteração, motivo e impactos
    F->>F: valida e grava proposta pendente
    F-->>M: identificador e link para aprovação
    P->>F: revisa e aprova na interface
    F->>F: confere validade e versão, executa e audita
    F-->>P: resultado
```

O caso de uso de alteração recebe a identidade do solicitante. Identidade de agente sem proposta aprovada é recusada na aplicação, e não apenas no adaptador. Detalhes no [ADR-0008](adr/0008-aprovacao-fora-do-canal-do-modelo.md).

### Planejamento do dia

`assistant` reúne tarefas e disponibilidade → `planning` calcula conflitos → o modelo explica e sugere → reorganizações viram propostas. Conflitos e somas de duração são calculados em código, não pelo modelo.

## Fronteiras transacionais

- Uma transação por caso de uso, aberta na camada de aplicação.
- Alteração e auditoria são confirmadas juntas.
- Na aprovação: bloquear a proposta, conferir estado e versão, executar, marcar como executada e auditar, tudo em uma transação. Isso impede execução dupla.
- **Nenhuma chamada a modelo ocorre dentro de transação.**
- Cada módulo é dono das próprias tabelas.

## Erros, configuração e observabilidade

- Erros de negócio têm tipos explícitos; cada adaptador os traduz para HTTP ou MCP.
- Configuração vem do ambiente e falha na inicialização se for inválida.
- Logs estruturados levam identificador de correlação e omitem segredos e o conteúdo de tarefas.

## Estratégia de testes

Limites de módulo e camadas são verificados automaticamente. Veja [TESTING](TESTING.md).

## Quando rever esta arquitetura

- Um módulo precisa escalar ou ser implantado separadamente por motivo medido.
- A execução de agentes de desenvolvimento entra em escopo: seu executor será um processo separado.
