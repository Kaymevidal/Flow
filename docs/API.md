# APIs e contratos

**Estado: saúde, sessão e tarefas estão implementadas.** Os demais contratos são propostas.

## Visão geral

| Contrato | Consumidor | Estado |
|---|---|---|
| Saúde | Pessoa que opera, ferramentas locais | **Existente** |
| REST: sessão e tarefas | Interface web | **Existente** |
| REST: demais recursos | Interface web | Pendente de especificação |
| Servidor MCP | ChatGPT, Claude e outros clientes | Proposto; ver [MCP](MCP.md) |
| Porta de modelos | `assistant`, `devagents` | Proposto |
| Interfaces entre módulos | Módulos internos | Proposto; ver [ARCHITECTURE](ARCHITECTURE.md#contratos-entre-módulos) |
| Eventos internos | — | Não justificados por enquanto |

## Saúde

| Caminho | Responde | Sucesso | Falha |
|---|---|---|---|
| `GET /health/liveness` | A aplicação está no ar? Não consulta o banco | 200 `{"status":"UP"}` | Sem resposta |
| `GET /health/readiness` | A aplicação e o banco estão disponíveis? | 200 `{"status":"UP"}` | 503 `{"status":"DOWN"}` |

`GET /health` agrega todas as verificações e também lista os nomes dos grupos. Nenhum deles informa causa, versão, endereço ou configuração. São públicos, sem autenticação, e o servidor escuta só em `127.0.0.1` por padrão. Com o banco fora, a resposta de `readiness` pode levar cerca de 5 segundos, o limite de espera por conexão.

Nenhum outro endpoint do Actuator é acessível.

## Sessão

| Operação | Sucesso | Falhas |
|---|---|---|
| `POST /session` com `{"email","password"}` | 204 e cookie `SESSION` | 400, 401, 403, 429 |
| `GET /session` | 200 `{"id","name","email"}` | 401 |
| `DELETE /session` | 204 | 401, 403 |

- **CSRF:** toda alteração, inclusive entrar e sair, exige o cabeçalho `X-XSRF-TOKEN` com o valor do cookie `XSRF-TOKEN`. Para obtê-lo antes do login, chame `GET /session`: ele entrega o cookie mesmo ao responder 401. O token muda ao entrar e ao sair.
- **Conta inexistente e senha errada** recebem a mesma resposta 401.
- **429** informa em `Retry-After` quantos segundos esperar.
- Exceto a saúde e o login, toda rota exige sessão, mesmo as inexistentes.

## Tarefas

| Operação | Sucesso | Falhas próprias |
|---|---|---|
| `POST /tasks` | 201, `Location` e a tarefa | 400 |
| `GET /tasks?status=&page=0&size=20` | 200 `{"items","page","size","totalItems"}` | 400 |
| `GET /tasks/{id}` | 200 e a tarefa | 400, 404 |
| `PUT /tasks/{id}` | 200 e a tarefa | 400, 404, 409 |
| `POST /tasks/{id}/completion` | 200 e a tarefa concluída | 400, 404 |
| `DELETE /tasks/{id}/completion` | 200 e a tarefa reaberta | 400, 404 |

| Campo | Entrada | Regra |
|---|---|---|
| `title` | Obrigatório | 1 a 200 caracteres, sem espaços nas pontas |
| `description` | Opcional | Até 10.000 caracteres; em branco equivale a ausente |
| `priority` | Opcional ao criar, obrigatória ao editar | `LOW`, `NORMAL` (padrão) ou `HIGH` |
| `dueDate` | Opcional | Data `AAAA-MM-DD`, sem hora; pode estar no passado |
| `version` | Obrigatória ao editar | A versão lida; se a tarefa mudou desde então, 409 |
| `id`, `status`, `completedAt`, `createdAt`, `updatedAt` | Só na resposta | `status` é `OPEN` ou `COMPLETED` |

- `PUT` substitui a tarefa: omitir `description` ou `dueDate` remove o valor.
- Campos desconhecidos ou só de resposta são recusados com 400, e valores não são convertidos de tipo (`"title": 5` é inválido).
- Concluir uma tarefa já concluída ou reabrir uma já aberta não altera nada. Reabrir apaga `completedAt`; a data original permanece só na auditoria. Uma tarefa concluída ainda pode ser editada.
- A lista vem da mais recente para a mais antiga, com `size` de 1 a 100 e filtro opcional `status`.
- Ainda não há exclusão.

## REST

Visão por recurso, incluindo o que ainda não existe. Os demais endpoints serão definidos na etapa correspondente.

| Recurso | Operações | Entrada | Saída | Autorização |
|---|---|---|---|---|
| Sessão | Entrar, sair, consultar identidade | Credencial | Identidade | Pública só para entrar |
| Tarefas | Criar, consultar, listar, editar, concluir, reabrir; excluir (não implementado) | Ver [Tarefas](#tarefas) | Tarefa e versão | Pessoa dona do dado |
| Projetos e agrupamentos | Criar, consultar, editar, excluir; associar tarefas | Pendente | Pendente | Pessoa dona do dado |
| Propostas | Listar, consultar, aprovar, rejeitar | Identificador e versão exibida | Estado e resultado | **Somente sessão humana** |
| Planejamento | Consultar conflitos e sugestão do dia | Período | Sugestão, sem alterar dados | Pessoa dona do dado |
| Conversa com o agente | Enviar mensagem, receber resposta | Texto; áudio após a PD-12 | Resposta, possivelmente em fluxo | Pessoa |
| Memórias | Listar, corrigir, apagar | Pendente | Pendente | Pessoa dona do dado |
| Auditoria | Consultar | Período e filtros | Registros | Pessoa dona do dado |

### Convenções

- JSON; datas em ISO 8601.
- Erros em `application/problem+json` (RFC 9457), sem detalhes internos. Já configurado no backend.
- Listagens sempre paginadas, com limite máximo.
- Edição com versão, para detectar conflito.
- Formato validado na entrada; regra de negócio, no domínio.

| Situação | HTTP |
|---|---|
| Entrada malformada ou inválida | 400 |
| Sem autenticação | 401 |
| Sem permissão | 403 |
| Inexistente ou de outra pessoa | 404 |
| Conflito de versão, proposta já decidida ou expirada | 409 |
| Regra de negócio violada | 422 |
| Limite excedido | 429 |

### Segurança

Sessão web com cookie `HttpOnly`, `Secure` e `SameSite`, proteção contra CSRF e CORS restrito à origem da interface. Veja [SECURITY](SECURITY.md).

## Porta de modelos

Interna ao Flow, sem tipos de fornecedor ([ADR-0003](adr/0003-independencia-de-provedor.md)).

| Aspecto | Proposta |
|---|---|
| Objetivo | Gerar respostas e pedidos de ferramenta sem expor o provedor |
| Entrada | Mensagens, ferramentas permitidas, requisitos de capacidade, limite de tokens, prazo |
| Saída | Texto ou pedido de ferramenta, motivo de término, uso, modelo que atendeu; resposta única ou em fluxo |
| Capacidades | O adaptador declara contexto máximo, ferramentas, streaming e entrada de áudio |
| Seleção | Por configuração, segundo o tipo de uso; sem roteamento automático complexo no início |
| Validações | Tamanho do contexto antes do envio; argumentos de ferramenta sempre revalidados pelo Flow |
| Autorização | O modelo não recebe credencial do Flow; quem executa ferramentas é a aplicação, com o escopo do agente |
| Erros | Indisponível, limite de uso, contexto excedido, recusado, prazo esgotado, resposta inválida |
| Fallback | Só para falha temporária, com capacidades equivalentes e provedor autorizado a receber aqueles dados; nunca depois de iniciada a entrega do fluxo |
| Custos | Limite por requisição e por período; uso registrado; ao atingir o limite, recusar |
| Segurança | Chaves só no ambiente; conteúdo fora dos logs |

Adaptadores previstos: um compatível com a API da OpenAI, que cobre servidores locais e o FreeLLMAPI (`/v1`), e adaptadores nativos se algum recurso exigir.
