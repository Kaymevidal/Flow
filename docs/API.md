# APIs e contratos

**Estado: só a verificação de saúde está implementada.** Os demais contratos são propostas. Caminhos, campos e códigos não são definitivos enquanto o modelo de tarefa estiver pendente ([PD-07](DECISIONS.md#pd-07)).

## Visão geral

| Contrato | Consumidor | Estado |
|---|---|---|
| Saúde | Pessoa que opera, ferramentas locais | **Existente** |
| REST | Interface web | Pendente de especificação |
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

## REST

Operações por recurso. Os endpoints serão definidos na etapa correspondente.

| Recurso | Operações | Entrada | Saída | Autorização |
|---|---|---|---|---|
| Sessão | Entrar, sair, consultar identidade | Credencial | Identidade | Pública só para entrar |
| Tarefas | Criar, consultar, listar, editar, excluir | Campos da PD-07; versão ao editar | Tarefa e versão | Pessoa dona do dado |
| Projetos e agrupamentos | Criar, consultar, editar, excluir; associar tarefas | Pendente | Pendente | Pessoa dona do dado |
| Propostas | Listar, consultar, aprovar, rejeitar | Identificador e versão exibida | Estado e resultado | **Somente sessão humana** |
| Planejamento | Consultar conflitos e sugestão do dia | Período | Sugestão, sem alterar dados | Pessoa dona do dado |
| Conversa com o agente | Enviar mensagem, receber resposta | Texto; áudio após a PD-12 | Resposta, possivelmente em fluxo | Pessoa |
| Memórias | Listar, corrigir, apagar | Pendente | Pendente | Pessoa dona do dado |
| Auditoria | Consultar | Período e filtros | Registros | Pessoa dona do dado |

### Convenções propostas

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
