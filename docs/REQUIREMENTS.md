# Requisitos

**Classificação usada em toda a documentação**

- **Confirmado**: requisito ou decisão expressamente definida.
- **Existente**: implementação encontrada no repositório.
- **Proposto**: solução técnica recomendada, ainda não aprovada.
- **Pendente**: decisão que precisa ser tomada.
- **Incompatível**: implementação que contraria um requisito confirmado.

Todos os itens numerados abaixo são **Confirmados**. RF-01 (exceto exclusão), RF-03, RF-04 (só data), RF-06 (só conclusão) e RF-07 estão *Existentes* na API; os demais requisitos funcionais ainda não. Nada é *Incompatível*. Os requisitos não funcionais começaram a ser atendidos na fundação do backend, sem estar completos. A coluna "Falta especificar" indica o que ainda está pendente.

## Tarefas e projetos

| ID | Requisito | Falta especificar |
|---|---|---|
| RF-01 | Criar, consultar, editar e excluir tarefas | Campos obrigatórios; exclusão reversível ou permanente |
| RF-02 | Organizar tarefas em projetos e agrupamentos | O que é um agrupamento; se há hierarquia ou subtarefas |
| RF-03 | Definir prioridades | Escala |
| RF-04 | Registrar prazos | Data ou data e hora; fuso; recorrência |
| RF-05 | Registrar duração estimada | Unidade |
| RF-06 | Acompanhar andamento e conclusão | Estados e transições |
| RF-07 | Manter os dados persistentes fora das conversas com IA | — |
| RF-08 | Permitir organização flexível das atividades | O que é flexível: visões, etiquetas ou campos livres |

As lacunas estão reunidas em [PD-07](DECISIONS.md#pd-07).

## Agente pessoal e planejamento

| ID | Requisito | Falta especificar |
|---|---|---|
| RF-09 | Analisar o contexto das atividades | — |
| RF-10 | Auxiliar na definição de prioridades | Critérios |
| RF-11 | Avaliar duração estimada e disponibilidade | Origem da disponibilidade ([PD-08](DECISIONS.md#pd-08)) |
| RF-12 | Identificar conflitos entre compromissos e tarefas | Origem dos compromissos ([PD-08](DECISIONS.md#pd-08)) |
| RF-13 | Auxiliar na organização do dia e sugerir reorganizações | — |
| RF-14 | Usar memória contextual para melhorar recomendações | O que guardar, por quanto tempo, com qual aprovação ([PD-06](DECISIONS.md#pd-06)) |
| RF-15 | Interagir por texto e áudio | Transcrição, armazenamento e resposta falada ([PD-12](DECISIONS.md#pd-12)) |
| RF-16 | Elaborar planejamentos e sugestões de forma autônoma | Gatilho: sob demanda ou agendado |

## Autorização

| ID | Requisito |
|---|---|
| RF-17 | Antes de qualquer alteração de dados, o agente apresenta a alteração, explica o motivo, informa os impactos e pede aprovação explícita |
| RF-18 | A alteração só é executada após a aprovação |
| RF-19 | A mesma regra vale para operações via MCP |
| RF-20 | Exclusões exigem aprovação explícita, com atenção especial às permanentes |

## Integração com IA

| ID | Requisito |
|---|---|
| RF-21 | Integrar com ChatGPT e Claude, permitindo consultar o contexto autorizado e interagir com os dados persistentes |
| RF-22 | REST e MCP reutilizam as mesmas regras e casos de uso |
| RF-23 | Operações MCP têm validação de argumentos, autorização, tratamento de erros e auditoria |
| RF-24 | Abstração de provedores: seleção de modelo, roteamento, limites de contexto, ferramentas, streaming, falhas, custos e fallback quando compatível |

## Desenvolvimento assistido (futuro)

| ID | Requisito |
|---|---|
| RF-25 | Decompor tarefas, distribuí-las entre agentes especializados e gerenciar dependências |
| RF-26 | Compartilhar contexto de forma controlada e acompanhar a execução |
| RF-27 | Integrar com Git e executar alterações de forma isolada |
| RF-28 | Rodar testes automatizados, revisão independente e auditoria técnica antes da integração controlada |
| RF-29 | Nenhum agente aprova as próprias alterações; o auditor é independente de quem implementou |

## Requisitos não funcionais

| ID | Requisito |
|---|---|
| RNF-01 | Baixo acoplamento, alta coesão, SOLID e separação de responsabilidades |
| RNF-02 | Segurança por padrão e credenciais fora do código e da documentação |
| RNF-03 | Validação de entrada e tratamento explícito de erros |
| RNF-04 | Logs estruturados e auditoria de operações |
| RNF-05 | Testes automatizados e código testável |
| RNF-06 | Preferência por ferramentas gratuitas e execução local; condições pagas são registradas |
| RNF-07 | Nenhum agente tem acesso irrestrito ao ambiente do desenvolvedor |
| RNF-08 | Limites de execução, CPU, memória, tokens, custo e concorrência para agentes |
| RNF-09 | Documentação atualizada junto das mudanças |

Metas numéricas de desempenho, disponibilidade e retenção **não foram definidas**.
