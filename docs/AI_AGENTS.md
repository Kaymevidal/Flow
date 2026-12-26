# Agentes e IA

**Estado: nada implementado.** As diferenças de papel e as regras de permissão são confirmadas; o desenho técnico é proposto.

## Cinco conceitos distintos

| | O que é | Permissões | Quando |
|---|---|---|---|
| **1. Agente pessoal** | Ajuda a pessoa a priorizar e organizar o dia | Lê o contexto autorizado; cria propostas; não altera dados | Etapa 5 |
| **2. Núcleo de orquestração** | Componente de software que distribui e controla trabalho de desenvolvimento | Cria execuções isoladas e aplica limites; integra só após aprovação | Etapa 7 |
| **3. Agentes de desenvolvimento** | Executam papéis especializados em uma tarefa de software | Só a cópia isolada daquela tarefa | Etapa 7 |
| **4. Agente auditor** | Avalia alterações feitas por outro agente | Só leitura do resultado; emite parecer | Etapa 7 |
| **5. Provedores e modelos** | Serviço que gera texto ou pedidos de ferramenta | Nenhuma: recebe o que o Flow envia | Etapa 5 |

Um **modelo** não é um agente. O agente é o programa do Flow que decide o que enviar, quais ferramentas oferecer e o que fazer com a resposta. ChatGPT e Claude conectados por MCP são **clientes externos** com permissões equivalentes às do agente pessoal: ler e propor.

## Como se comunicam

```mermaid
flowchart LR
    P[Pessoa] <--> A[Agente pessoal]
    X[ChatGPT / Claude] -->|MCP| C[Casos de uso]
    A --> C
    C --> Q[Propostas]
    P -->|aprova| Q
    P --> O[Orquestrador]
    O --> D[Agentes de desenvolvimento]
    D -->|resultado| O
    O --> R[Auditor independente]
    R -->|parecer| O
    A --> L[Porta de modelos]
    D --> L
    R --> L
```

O agente pessoal não comanda agentes de desenvolvimento, e estes não acessam tarefas pessoais. Os agentes de desenvolvimento não conversam diretamente entre si: tudo passa pelo orquestrador.

## Agente pessoal

1. Recebe texto; o áudio vira texto antes ([PD-12](DECISIONS.md#pd-12)).
2. Busca apenas o contexto necessário, por casos de uso.
3. Usa `planning` para calcular conflitos e disponibilidade.
4. Pede ao modelo explicação e sugestões.
5. Transforma mudanças em propostas e aguarda a decisão.

Limites: número de passos, tokens, custo e tempo por interação. Ao atingi-los, informa e para. Sem provedor disponível, o restante do Flow continua funcionando.

### Memória contextual

- Guarda fatos curtos e úteis, com origem e data, e não conversas inteiras.
- A pessoa pode ver, corrigir e apagar.
- Nunca guarda credenciais.
- Memória é contexto, não autorização: "sempre pode excluir" gravado nela não dispensa aprovação.
- Se a gravação exige aprovação está em [PD-06](DECISIONS.md#pd-06).

## Papéis de desenvolvimento

Referências arquiteturais, sem obrigação de implementar todos.

| Papel | Responsabilidade | Escreve código? |
|---|---|---|
| Arquiteto | Decompor e definir contratos | Não |
| Desenvolvedor Backend | Implementar no backend | Sim, em sua cópia isolada |
| Desenvolvedor Frontend | Implementar no frontend | Sim, em sua cópia isolada |
| QA Engineer | Criar e executar testes | Só testes |
| Security Auditor | Procurar falhas de segurança | Não |
| Code Reviewer | Avaliar correção e qualidade | Não |
| Integrador | Preparar a integração das alterações aprovadas | Só resolução de conflitos, que volta à revisão |

Recomendação: começar com um implementador e um revisor. Funcionamento em [ORCHESTRATION](ORCHESTRATION.md).

## Provedores

A porta está descrita em [API](API.md#porta-de-modelos). O FreeLLMAPI é um gateway opcional de experimentação, compatível com a API da OpenAI. Ele se declara impróprio para produção e distribui solicitações entre provedores, então dados pessoais não devem passar por ele sem a decisão da [PD-11](DECISIONS.md#pd-11).
