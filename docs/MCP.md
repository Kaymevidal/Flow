# Integração MCP

**Estado: não implementada.** Nenhuma ferramenta existe. A integração com ChatGPT e Claude é requisito; o desenho abaixo é proposta. Fatos externos foram consultados em 2026-12-26.

## Papel

O servidor MCP é um adaptador de entrada sobre os mesmos casos de uso da API REST ([ADR-0002](adr/0002-casos-de-uso-compartilhados.md)). Ele traduz protocolo, identidade e erros, sem regras próprias.

## Alcance de rede

ChatGPT e os aplicativos do Claude acessam servidores remotos pela internet, a partir da infraestrutura dos fornecedores. `localhost` não é alcançável por eles.

| Cliente | Transporte | O que exige |
|---|---|---|
| Claude Code e Claude Desktop | stdio (local) | Servidor na mesma máquina |
| Claude (web, desktop, celular) | Streamable HTTP | URL pública ou túnel, com autenticação |
| ChatGPT | Streamable HTTP | URL do servidor ou o túnel MCP oferecido pela OpenAI; OAuth ou sem autenticação |

O Flow **não** deve usar o modo sem autenticação, pois expõe dados pessoais. A escolha está em [PD-09](DECISIONS.md#pd-09). A disponibilidade por plano do ChatGPT não foi verificada.

## Autenticação

- **Remoto:** OAuth, com o Flow validando emissor, audiência, validade e escopo do token. O servidor publica os metadados de recurso protegido (RFC 9728), exigidos pela especificação.
- **Claude** também aceita credencial fixa em cabeçalho, opção mais simples para uso individual. A documentação do ChatGPT consultada lista apenas OAuth ou ausência de autenticação.
- **Pendente:** qual servidor de autorização usar. É o item mais trabalhoso da integração remota.
- **stdio:** credencial recebida do ambiente local, com os mesmos escopos de agente.

## Ferramentas previstas

Nomes ilustrativos. Entradas dependem da [PD-07](DECISIONS.md#pd-07).

### Leitura — escopo `flow.read`

| Ferramenta | Entrada | Saída |
|---|---|---|
| `search_tasks` | Filtros, limite | Tarefas resumidas |
| `get_task` | Identificador | Tarefa e versão |
| `list_projects` | Limite | Projetos |
| `get_day_overview` | Data | Tarefas, disponibilidade e conflitos |
| `get_proposal` | Identificador | Estado da proposta |

### Escrita — escopo `flow.propose`

| Ferramenta | Entrada | Efeito |
|---|---|---|
| `propose_task_creation` | Dados, motivo, impactos | Cria proposta |
| `propose_task_update` | Identificador, versão, mudanças, motivo, impactos | Cria proposta |
| `propose_task_deletion` | Identificador, versão, motivo, impactos | Cria proposta destacada como exclusão |

**Nenhuma ferramenta altera tarefas nem aprova propostas** ([ADR-0008](adr/0008-aprovacao-fora-do-canal-do-modelo.md)). A resposta deixa claro que nada foi alterado e indica onde aprovar. Como o Flow calcula o impacto real (antes e depois), o texto do modelo é exibido apenas como justificativa.

### Anotações

Ferramentas de leitura declaram `readOnlyHint`; o ChatGPT trata as demais como escrita. As anotações melhoram a experiência e não substituem a autorização.

## Recursos e contexto

Começar só com ferramentas. Recursos MCP entram se um cliente usado se beneficiar deles. O contexto compartilhado segue o mínimo necessário: apenas dados da pessoa, com limite de quantidade, sem memória nem auditoria por padrão.

## Validação e erros

- Esquema de entrada estrito, com tamanhos máximos e sem campos desconhecidos.
- Revalidação nos casos de uso.

| Situação | Resposta |
|---|---|
| Argumento inválido ou regra violada | Resultado com `isError: true` e mensagem que permita correção |
| Ferramenta inexistente ou requisição malformada | Erro JSON-RPC |
| Token ausente ou inválido | HTTP 401 |
| Escopo insuficiente | HTTP 403 |
| Falha interna | Mensagem genérica com identificador de correlação |

## Segurança do transporte

- Validar o cabeçalho `Origin`, como exige a especificação, sem bloquear os clientes legítimos.
- Em execução local, escutar só em `127.0.0.1`.
- Limitar taxa e tamanho das requisições.
- Tratar textos de tarefas como dados não confiáveis: podem conter instruções maliciosas para o modelo.

## Auditoria

Cada chamada registra identidade, cliente informado, ferramenta, resultado, duração, correlação e proposta gerada. Argumentos são registrados sem o conteúdo pessoal.

## Compatibilidade de versões

| Revisão | Característica | Plano |
|---|---|---|
| 2026-07-28 | Sem sessão; versão em cada requisição; `server/discover` | Aceitar |
| 2025-11-25 | Handshake `initialize` | Aceitar enquanto houver cliente |
| Anteriores | — | Só se um teste real mostrar necessidade |

Análise no [ADR-0009](adr/0009-mcp-versoes-e-sdk.md).

## Fontes

- [Especificação MCP 2026-07-28](https://modelcontextprotocol.io/specification/2026-07-28/changelog)
- [Servidores MCP para Claude](https://claude.com/docs/connectors/building)
- [Modo de desenvolvedor do ChatGPT](https://developers.openai.com/api/docs/guides/developer-mode)
- [MCP Java SDK](https://github.com/modelcontextprotocol/java-sdk)
