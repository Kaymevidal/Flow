# ADR-0008 — Aprovação imposta pelo servidor, fora do canal do modelo

**Estado:** Proposta ([PD-05](../DECISIONS.md#pd-05))

## Contexto
O [ADR-0001](0001-aprovacao-humana-obrigatoria.md) exige aprovação. Clientes de IA têm confirmações próprias, mas o Flow não as controla:

- A especificação MCP recomenda confirmação humana, sem dar ao servidor prova de que ela ocorreu.
- O ChatGPT pede confirmação para escrita por padrão, mas permite lembrar a escolha durante a conversa.
- As anotações de ferramenta são apenas indicações sobre o comportamento.

## Problema
Garantir a aprovação qualquer que seja o cliente, inclusive se o modelo tentar aprovar a si mesmo.

## Alternativas consideradas
| Alternativa | Avaliação |
|---|---|
| Confiar na confirmação do cliente | Não verificável pelo servidor |
| Parâmetro `confirmado=true` | O modelo pode preenchê-lo |
| Ferramenta MCP de aprovação | O modelo pode chamá-la |
| Pergunta do servidor durante a chamada (elicitação MCP) | Suporte varia por cliente, e é o cliente quem responde |
| **Proposta persistida, aprovada na interface do Flow** | O servidor verifica a identidade de quem aprova |

## Decisão
Recomenda-se:

1. Agentes só leem e **criam propostas**, com alteração, motivo e impactos.
2. A aprovação ocorre em sessão humana autenticada no Flow. Credenciais de agente não têm esse escopo.
3. A aprovação vale para o conteúdo exato exibido, uma única vez e por tempo limitado.
4. Se o registro mudou desde a proposta, ela fica desatualizada e não é executada.
5. Execução e auditoria ocorrem na mesma transação.

## Consequências
- Um cliente mal configurado ou induzido não consegue alterar dados.
- A pessoa precisa abrir o Flow para aprovar; o retorno da ferramenta pode trazer um link.
- Gravar a proposta é uma escrita interna de controle; não altera tarefas nem projetos.
