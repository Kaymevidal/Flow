# Decisões

Índice de ADRs e lista única de decisões pendentes. Os demais documentos apontam para cá.

## ADRs

| ADR | Decisão | Estado |
|---|---|---|
| [0001](adr/0001-aprovacao-humana-obrigatoria.md) | Aprovação humana obrigatória para alterações feitas por agentes | **Aceita** |
| [0002](adr/0002-casos-de-uso-compartilhados.md) | REST e MCP compartilham os mesmos casos de uso | **Aceita** |
| [0003](adr/0003-independencia-de-provedor.md) | Independência de provedor de IA | **Aceita** |
| [0004](adr/0004-monolito-modular.md) | Monólito modular | **Aceita** |
| [0005](adr/0005-backend-java-spring.md) | Backend em Java 21 e Spring Boot | **Aceita** |
| [0006](adr/0006-frontend-react-typescript.md) | Frontend em React e TypeScript | Proposta |
| [0007](adr/0007-postgresql-flyway.md) | PostgreSQL e Flyway | **Aceita** |
| [0008](adr/0008-aprovacao-fora-do-canal-do-modelo.md) | Aprovação imposta pelo servidor, fora do canal do modelo | Proposta |
| [0009](adr/0009-mcp-versoes-e-sdk.md) | Versões do MCP e SDK | Proposta |
| [0010](adr/0010-isolamento-dos-agentes-de-desenvolvimento.md) | Isolamento dos agentes de desenvolvimento | Proposta |

Os ADRs 0001 a 0003 registram regras expressas na definição do projeto. Os ADRs 0004, 0005 e 0007 foram aprovados com a stack da etapa 1. Os demais aguardam aprovação.

## Decisões pendentes

"Bloqueia" indica a etapa do [roadmap](ROADMAP.md) que não deve começar sem a resposta.

<a id="pd-01"></a>
### PD-01 — Backend · resolvida
Java 21 com Spring Boot 4.2. Registrada no [ADR-0005](adr/0005-backend-java-spring.md).

<a id="pd-02"></a>
### PD-02 — Frontend · bloqueia a etapa 3
React com TypeScript em SPA (recomendado), Next.js ou páginas renderizadas pelo backend. React com TypeScript já foi indicado como direção; falta aprovar o ADR, que inclui o formato SPA e a ferramenta de build. Análise no [ADR-0006](adr/0006-frontend-react-typescript.md).

<a id="pd-03"></a>
### PD-03 — Banco de dados e versão · resolvida
PostgreSQL 18. Registrada no [ADR-0007](adr/0007-postgresql-flyway.md).

<a id="pd-04"></a>
### PD-04 — Uma pessoa ou várias · bloqueia a etapa 2
| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Usuário único, com autenticação (recomendada)** | Menor escopo; atende ao uso pessoal | Abrir a outros exige migração |
| B. Multiusuário desde o início | Pronto para terceiros | Cadastro, recuperação de conta, isolamento e obrigações sobre dados de terceiros |

Na opção A, recomenda-se que cada registro já guarde seu dono: custa uma coluna e evita a migração mais difícil.

<a id="pd-05"></a>
### PD-05 — Onde a aprovação acontece · bloqueia a etapa 4
| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Só na interface do Flow (recomendada)** | O modelo não consegue aprovar por conta própria | Exige trocar de tela ao usar ChatGPT ou Claude |
| B. Ferramenta MCP de aprovação | Fluido na conversa | O próprio modelo pode chamá-la; depende da confirmação do cliente |
| C. Mista: B para baixo risco, A para exclusões | Equilíbrio | Mais regras, e baixo risco precisa de definição |

Análise no [ADR-0008](adr/0008-aprovacao-fora-do-canal-do-modelo.md).

<a id="pd-06"></a>
### PD-06 — Memória contextual exige aprovação? · bloqueia a etapa 6
A regra confirmada cobre ações "que modifiquem os dados". Falta decidir se gravar uma memória entra nela.

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Aprovar cada memória (recomendada)** | Leitura literal da regra; evita memória falsa ou injetada | Mais interrupções |
| B. Gravar e permitir revisar e apagar | Fluido | Exige que você declare a exceção |

<a id="pd-07"></a>
### PD-07 — Modelo de tarefa · bloqueia a etapa 2
Precisam de resposta: campos obrigatórios; estados e transições; escala de prioridade; prazo com ou sem hora; subtarefas; o que é um agrupamento; recorrência; exclusão. Para exclusão, recomenda-se lixeira com restauração e exclusão permanente como ação separada.

<a id="pd-08"></a>
### PD-08 — Disponibilidade e compromissos · bloqueia a etapa 5
Cadastro manual no Flow (recomendado para começar: sem dependência externa) ou integração com um calendário externo, que não foi definida como requisito.

<a id="pd-09"></a>
### PD-09 — Como ChatGPT e Claude alcançam o Flow · bloqueia a etapa 4
| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Primeiro cliente local por stdio; remoto depois (recomendada)** | Sem exposição à internet | Não atende ao ChatGPT |
| B. Túnel para a máquina local | Atende aos dois | A máquina precisa estar ligada; expõe o serviço |
| C. Hospedagem com HTTPS | Sempre disponível | Custo possível, operação e segurança |

O requisito de integrar o ChatGPT só é atendido com B ou C. Ambos exigem autenticação do servidor MCP.

<a id="pd-10"></a>
### PD-10 — Versões do MCP · bloqueia a etapa 4
Aceitar a revisão atual e a anterior (recomendado) ou apenas uma. Análise no [ADR-0009](adr/0009-mcp-versoes-e-sdk.md).

<a id="pd-11"></a>
### PD-11 — Provedor do agente pessoal e privacidade · bloqueia a etapa 5
Modelo local (dados não saem da máquina; qualidade limitada pelo hardware), API paga (qualidade; custo) ou gateway gratuito (sem custo; sem garantia, com termos de cada provedor). Recomendação: começar por um adaptador compatível com a API da OpenAI, que cobre os três casos, e decidir explicitamente **quais dados** podem sair.

<a id="pd-12"></a>
### PD-12 — Áudio · bloqueia a etapa 6
Transcrição local ou por provedor; guardar ou descartar o áudio; responder por voz ou só por texto. Recomendação: transcrever, descartar o áudio e tratar o resultado como texto.

<a id="pd-13"></a>
### PD-13 — Licença e idioma · bloqueia a etapa 0
- **Licença:** MIT (simples e permissiva), Apache-2.0 (inclui cláusula de patentes) ou nenhuma. Recomendação: MIT, por ser portfólio.
- **Idioma:** recomenda-se código em inglês e documentação em português, com README em inglês se o público for internacional. A fundação do backend seguiu essa recomendação, sem que ela esteja aprovada.

<a id="pd-14"></a>
### PD-14 — Isolamento dos agentes de desenvolvimento · bloqueia a etapa 7
Worktree com contêiner (recomendado), só worktree ou máquina virtual. Análise no [ADR-0010](adr/0010-isolamento-dos-agentes-de-desenvolvimento.md).

<a id="pd-15"></a>
### PD-15 — Hospedagem de produção
Somente local ou servidor. Não bloqueia as primeiras etapas, mas está ligada à [PD-09](#pd-09).

## Decisões técnicas da etapa 1

Escolhas reversíveis, que não justificam um ADR.

| Decisão | Motivo |
|---|---|
| Um único projeto Maven, com pacote raiz `io.github.kaymevidal.flow` | Segue a estrutura planejada; o nome usa o domínio que a conta do GitHub controla |
| Nenhum pacote de módulo criado | `identity`, `audit` e `tasks` não estavam no escopo; pacotes vazios simulariam arquitetura |
| Saúde pelo Spring Boot Actuator | Um módulo próprio repetiria o que ele já oferece |
| Acesso ao banco por JDBC, sem JPA | Ainda não há entidades; JPA ou Spring Data JDBC será decidido com o primeiro modelo |
| Variável de banco ausente interrompe a partida | O Spring usaria o texto `${...}` como valor; `RequiredDatabaseSettings` impede isso |
| Schema `flow` separado do `public` | Valida a primeira migração e isola os dados da aplicação |
| Histórico do Flyway fixado no schema `public` | Sem isso, o usuário `flow` faria o Flyway procurar o histórico no schema `flow` e a segunda partida falharia |
| Migrações executadas na partida | Adequado a uma instância local; rever se houver várias instâncias |
| ArchUnit adiado para o primeiro módulo | Sem módulos, as regras não verificariam nada |
| JUnit 6, e não 5 | É a versão gerenciada pelo Spring Boot 4.2, com a mesma API Jupiter |

## Como registrar decisões

Uma decisão relevante e difícil de reverter ganha um ADR em `adr/`, com número sequencial. O estado só muda para *Aceita* com aprovação expressa. Um ADR aceito não é reescrito: é substituído por outro.
