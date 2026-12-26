# Segurança

**Estado: nenhum controle implementado.** As regras marcadas como confirmadas vêm da definição do projeto; os mecanismos são propostos.

## Regras confirmadas

1. Agentes não alteram dados sem aprovação explícita, em qualquer canal.
2. Exclusões têm atenção especial, sobretudo as permanentes.
3. Nenhum agente aprova as próprias alterações.
4. Nenhum agente tem acesso irrestrito ao ambiente do desenvolvedor.
5. Credenciais não ficam em código nem em documentação.

## Identidades e permissões

| Identidade | Ler | Propor | Alterar direto | Aprovar |
|---|---|---|---|---|
| Pessoa, em sessão autenticada | Sim | — | Sim | Sim |
| Agente pessoal | Contexto autorizado | Sim | Não | Não |
| Cliente MCP | Conforme escopo | Conforme escopo | Não | Não |
| Agente de desenvolvimento | Só sua tarefa | Resultado da tarefa | Não | Não |
| Auditor | Resultado avaliado | Parecer | Não | Não |

A permissão é verificada no caso de uso, a partir da identidade autenticada, e nunca de um parâmetro. Aprovação por MCP está em aberto na [PD-05](DECISIONS.md#pd-05).

## Ciclo da proposta

| Estado | Significado |
|---|---|
| Pendente | Aguarda decisão |
| Rejeitada | Recusada pela pessoa |
| Expirada | Passou do prazo |
| Desatualizada | O registro mudou desde a proposta |
| Executada | Aprovada e aplicada uma vez |
| Falhou | Aprovada, mas a execução não foi aplicada |

A tela de aprovação mostra o antes e depois calculado pelo Flow, o motivo do agente e a origem. Exclusão permanente aparece destacada e com confirmação própria. Alterações em lote listam todos os itens. O prazo de expiração está em aberto.

## Principais ameaças

| Ameaça | Controle proposto |
|---|---|
| Injeção de instruções em textos de tarefas, arquivos ou memórias | Agente só propõe; aprovação fora do canal do modelo |
| Modelo descreve uma mudança e envia outra | Antes e depois calculado pelo servidor |
| Aprovação repetida ou reutilizada | Uso único, conteúdo imutável, bloqueio transacional |
| Excesso de propostas até a aprovação virar automática | Limite de pendências; destaque por risco |
| Vazamento de dados para provedores | Contexto mínimo; lista de provedores autorizados ([PD-11](DECISIONS.md#pd-11)) |
| Exfiltração por link ou imagem na resposta do modelo | Não carregar conteúdo externo automaticamente; sanitizar a exibição |
| Token MCP roubado | Curta duração, audiência restrita, revogação, escopo sem alteração direta |
| Acesso a dados de outra pessoa | Filtro por dono em toda consulta, com teste |
| Código gerado malicioso | Isolamento do [ADR-0010](adr/0010-isolamento-dos-agentes-de-desenvolvimento.md) |
| Dependência comprometida | Versões fixas, análise automática, poucas dependências |
| Gasto inesperado | Limites de tokens, custo e taxa |

## Segredos e dados pessoais

- Segredos em variáveis de ambiente ou cofre; `.env` está ignorado e só um `.env.example` sem valores pode ser versionado.
- Antes de publicar o repositório, ativar varredura de segredos.
- Logs não contêm tokens, conteúdo de tarefas, mensagens nem áudio.
- Dados reais não são usados em testes, capturas ou demonstrações.
- A pessoa deve poder exportar e apagar os próprios dados: recomendação, ainda não requisito.

## Auditoria

Registro só com acréscimo: instante, identidade, canal, operação, alvo, proposta, resultado e correlação. A conta de banco da aplicação não deve poder alterar ou apagar esses registros. O prazo de retenção está em aberto.

## Exposição à rede

Por padrão, tudo escuta em `127.0.0.1`. Expor o MCP exige HTTPS, autenticação, limite de taxa e revisão de segurança prévia. O acesso ao grupo `docker` equivale a root na máquina ([DEVELOPMENT](DEVELOPMENT.md#acesso-ao-docker)).
