# Estratégia de testes

**Estado:** existem testes da fundação, de identidade, auditoria, tarefas e arquitetura. Interface e ponta a ponta com navegador continuam planejados.

## Testes existentes

Executados em `backend/`.

| Comando | O que roda | Docker |
|---|---|---|
| `./mvnw test` | Classes `*Test` | Não |
| `./mvnw verify` | As anteriores e as classes `*IT` | Sim |
| `../scripts/test-backup.sh` | Backup, restauração, recusas e falhas, em projeto Docker descartável | Sim |

| Classe | Verifica |
|---|---|
| `HealthEndpointTest` | Partida da aplicação; saúde com banco disponível e indisponível; resposta sem detalhes |
| `HttpExposureTest` | Endpoints administrativos ausentes; erros sem dados internos; nenhuma outra origem autorizada |
| `DatabaseSettingsTest` | Configuração vinda do ambiente; recusa quando falta variável |
| `ArchitectureTest` | Direção das camadas, independência de `identity` e `audit`, ausência de ciclos |
| `identity/`, `tasks/` (`*Test`) | Regras de domínio, casos de uso e contrato REST |
| `SessionIT`, `SessionLimitsIT` | Login, saída, CSRF, fixação, expiração e limite de tentativas |
| `AccountCommandLineTest`, `AccountCommandIT`, `AccountCommandProcessIT` | Comandos de conta: diálogo, efeitos no banco e processo real sem terminal |
| `AuditIT` | Registros e atomicidade |
| `AuthenticatedExposureIT` | Endpoints administrativos ausentes também para quem entrou |
| `TaskPersistenceIT` | Persistência, concorrência e restrições do banco |
| `TaskIsolationIT` | Casos negativos entre dois usuários, por HTTP real |
| `TaskStatusRaceIT` | Conclusão e reabertura simultâneas |
| `TaskLifecycleIT` | Uso completo de tarefas, por HTTP real |
| `DatabaseMigrationIT` | Conexão com PostgreSQL 18; migrações aplicadas uma única vez; schema criado |
| `DatabaseOutageIT` | Com o banco parado, a aplicação segue viva, mas deixa de estar pronta |

Sem Docker, `verify` **falha** em vez de pular testes, para que a ausência não passe por sucesso. O banco simulado dos testes sem Docker só responde à verificação de saúde; ele não comprova conexão nem migração.

Última execução registrada, em 2026-12-27: 185 testes sem Docker e 131 de integração com PostgreSQL 18.7, todos aprovados.

Os testes de integração usam o usuário `flow`, igual ao ambiente local. Isso importa: o PostgreSQL prioriza o schema com o nome do usuário, e outro nome esconderia falhas de resolução de schema.

## Estratégia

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
