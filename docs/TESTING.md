# Estratégia de testes

**Estado: não há testes nem código.** Estratégia proposta, dependente da stack.

| Nível | O que verifica | Ferramentas |
|---|---|---|
| Unitário | Regras de domínio e casos de uso, sem Spring nem banco | JUnit; Mockito só em portas |
| Integração | Persistência, migrações, transações e segurança | Testcontainers com PostgreSQL real |
| Arquitetura | Direção das dependências, ausência de ciclos, limites dos módulos | ArchUnit |
| Contrato | REST e ferramentas MCP: esquemas, erros, versões | Testes HTTP; suíte de conformidade do MCP |
| Interface | Comportamento de componentes | Vitest |
| Ponta a ponta | Poucos fluxos críticos | A definir na etapa 3 |

## Casos obrigatórios da aprovação

1. Identidade de agente chamando uma alteração diretamente é recusada.
2. Credencial de agente não aprova propostas.
3. Uma proposta executa no máximo uma vez, mesmo com aprovações simultâneas.
4. Proposta expirada, rejeitada ou desatualizada não executa.
5. O executado é idêntico ao aprovado.
6. Falha na auditoria desfaz a alteração.
7. REST e MCP aplicam a mesma regra.
8. Uma pessoa não acessa dados de outra.

## Testes com IA

- A suíte normal não chama modelos: usa uma implementação falsa da porta.
- Verificar o comportamento do Flow (limites, propostas, falhas), não o texto exato do modelo.
- Incluir tarefas com instruções maliciosas e conferir que nenhum dado muda.
- Avaliações com modelos reais são separadas, manuais e com limite de custo.

## Regras

- Correção de defeito vem com teste que o reproduz.
- Relógio injetado; testes sem espera fixa nem dependência de ordem.
- Sem H2 no lugar do PostgreSQL.
- Cobertura é indicador, não meta; nenhum percentual foi definido.
