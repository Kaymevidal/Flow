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
### PD-04 — Uma pessoa ou várias · resolvida
**Aprovada pelo responsável em 2026-12-27:** opção A. Uso pessoal, com autenticação real e `user_id` obrigatório em cada registro.

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Usuário único, com autenticação (recomendada)** | Menor escopo; atende ao uso pessoal | Abrir a outros exige migração |
| B. Multiusuário desde o início | Pronto para terceiros | Cadastro, recuperação de conta, isolamento e obrigações sobre dados de terceiros |

Na opção A, recomenda-se que cada registro já guarde seu dono: custa uma coluna e evita a migração mais difícil. Comparação detalhada em [SECURITY](SECURITY.md#modelo-de-usuários). A resposta muda sobretudo a [PD-18](#pd-18) e a [PD-20](#pd-20).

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
### PD-07 — Modelo de tarefa · parcialmente resolvida
**Definido pelo responsável em 2026-12-27:** prazo opcional, só com data; prioridade baixa, normal ou alta; conclusão e reabertura. Projetos, subtarefas e recorrência ficam fora do primeiro incremento.

**Adotado na implementação, aguardando confirmação:** só o título é obrigatório, e a prioridade padrão é normal.

Precisam de resposta: subtarefas; o que é um agrupamento; recorrência; exclusão. O prazo com hora poderá ser reavaliado conforme o uso. Para exclusão, recomenda-se lixeira com restauração e exclusão permanente como ação separada.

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

<a id="pd-16"></a>
### PD-16 — Com o que a pessoa entra · resolvida
**Aprovada pelo responsável em 2026-12-27:** opção A. E-mail normalizado e único; a referência interna é um UUID imutável.

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. E-mail (recomendada)** | Já serve a recuperação e a vários usuários no futuro | Guarda um dado pessoal; sem envio de e-mail, o endereço não é verificado |
| B. Nome de usuário | Menos dados pessoais | Exige acrescentar e-mail se houver recuperação ou terceiros |

Nas duas opções, a referência interna é um UUID, e o identificador de entrada pode mudar.

<a id="pd-17"></a>
### PD-17 — Como a pessoa se autentica · resolvida
**Aprovada pelo responsável em 2026-12-27:** opção A. Senha com Argon2id.

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Senha com Argon2id (recomendada)** | Funciona localmente, sem terceiros; resistente a quebra por hardware dedicado | Nova biblioteca (Bouncy Castle ou Password4j); sujeita a phishing |
| B. Senha com bcrypt | Já incluído no Spring Security | Limite de 72 bytes; menos resistente |
| C. Passkey | Resistente a phishing; sem senha | Ligada ao domínio, que pode mudar com a [PD-15](#pd-15); recuperação mais difícil |
| D. Provedor externo (OIDC) | Sem credencial no Flow | Depende de terceiro e de internet |

Recomenda-se reavaliar um segundo fator ou passkey antes de expor o Flow à rede.

<a id="pd-18"></a>
### PD-18 — Primeira conta e recuperação de acesso · resolvida
**Aprovada pelo responsável em 2026-12-27:** opção A. O comando só cria a primeira conta; contas adicionais dependem de nova decisão. Uso em [OPERATION](OPERATION.md#conta).

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Comando local, para criar a conta e redefinir a senha (recomendada)** | Nada exposto na rede; dispensa e-mail | Exige acesso à máquina; não atende a terceiros |
| B. Tela de primeiro acesso, enquanto não houver conta | Mais simples de usar | Quem chegar primeiro fica com a conta; não resolve a recuperação |
| C. Senha inicial em variável de ambiente | Fácil de automatizar | A senha fica em arquivo; troca obrigatória precisa ser imposta |
| D. Recuperação por e-mail | Necessária para terceiros | Serviço de envio, tokens e mais superfície de ataque |

Na opção A, redefinir a senha encerra todas as sessões e gera auditoria. Se a [PD-04](#pd-04) for multiusuário, D passa a ser necessária.

<a id="pd-19"></a>
### PD-19 — Sessão e duração · resolvida
**Aprovada pelo responsável em 2026-12-27:** opção A. Sessão no PostgreSQL, com 8 horas de inatividade e 7 dias no total.

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Sessão no PostgreSQL (recomendada)** | Encerramento imediato; sobrevive a reinício | Nova dependência (Spring Session). O esquema padrão guarda o identificador da sessão: quem lê o banco ou um backup alcança sessões ativas |
| B. Sessão em memória | Sem dependência; nada gravado | Reiniciar encerra o acesso; só uma instância |
| C. JWT no navegador | Sem estado no servidor | Encerramento imediato exige uma lista de revogação, o que anula a vantagem |

Duração sugerida: 8 horas de inatividade e 7 dias no total, com nova confirmação da senha para mudar credenciais e para excluir permanentemente. É mais do que o usual indicado pela OWASP (15 a 30 minutos de inatividade em aplicações de baixo risco); a troca é conforto em uso pessoal e local, e deve ser revista se o Flow for exposto. Um prazo menor protege melhor uma máquina desbloqueada, com mais logins.

<a id="pd-20"></a>
### PD-20 — Onde o isolamento entre donos é imposto · resolvida
**Aprovada pelo responsável em 2026-12-27:** opção A. Imposto pela aplicação, com restrições de integridade no PostgreSQL quando aplicáveis.

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Aplicação, chaves compostas e testes negativos (recomendada)** | Simples; o banco já recusa relações entre donos diferentes | Uma consulta sem filtro ainda vazaria dados |
| B. A mais *row-level security* no PostgreSQL | Segunda barreira, mesmo com erro na consulta | Dono informado a cada transação; exige a [PD-23](#pd-23) separada; mais difícil de depurar |

Se a [PD-04](#pd-04) for multiusuário, recomenda-se B.

<a id="pd-21"></a>
### PD-21 — Escopo e retenção da auditoria · resolvida
**Aprovada pelo responsável em 2026-12-27:** opção A. Só metadados, por 12 meses. A rotina de descarte ainda não existe e depende da [PD-23](#pd-23).

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Metadados, por 12 meses (recomendada)** | Rastreável, sem copiar conteúdo pessoal | Não permite reconstruir o valor anterior; exige rotina de descarte |
| B. Metadados, sem prazo | Histórico completo; sem rotina | Cresce sempre; guarda dados pessoais indefinidamente |
| C. Com valores anteriores e novos | Permite reconstruir alterações | Duplica conteúdo pessoal e dificulta apagá-lo |

O descarte é feito por conta separada da aplicação, que não pode apagar registros. Falta decidir também se a auditoria é mantida, sem identificar a pessoa, quando ela apagar a conta.

<a id="pd-22"></a>
### PD-22 — Como o login é auditado · resolvida
**Aprovada pelo responsável em 2026-12-27:** `identity` e `audit` permanecem independentes, como na opção B. `identity` publica eventos internos, e um adaptador no pacote raiz os registra na auditoria.

O grafo de [ARCHITECTURE](ARCHITECTURE.md#dependências-permitidas) diz que `identity` não usa nenhum módulo, mas login e credenciais precisam de auditoria.

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Permitir `identity` → `audit` (recomendada)** | Direto; sem ciclo, porque `audit` não usa nenhum módulo; mesma transação | Altera o grafo documentado |
| B. `identity` publica evento interno | Mantém os módulos separados | Mais indireção; a garantia transacional depende da configuração |

A opção A exige atualizar ARCHITECTURE depois da aprovação.

<a id="pd-23"></a>
### PD-23 — Contas do banco · bloqueia a etapa 2
| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Separar já: uma conta migra, outra opera (recomendada)** | Uma falha na aplicação não altera o esquema nem apaga auditoria | Mais uma credencial; ajustes no Compose, nos testes e nos volumes locais existentes |
| B. Manter a conta única por enquanto | Nada muda | A auditoria só com acréscimo não teria garantia no banco; separar depois exige rever permissões de todas as tabelas |

<a id="pd-24"></a>
### PD-24 — Backup · parcialmente resolvida
**Definido pelo responsável em 2026-12-27:** backup manual e local, sem envio automático nem exclusão automática. Uso em [OPERATION](OPERATION.md#backup). Continuam em aberto o agendamento, a cifragem do próprio arquivo e o tempo de guarda.

| Opção | Vantagens | Desvantagens |
|---|---|---|
| **A. Cópia diária cifrada, fora do volume e com cópia em outro dispositivo (recomendada)** | Protege contra erro, volume apagado e perda do disco | Exige guardar a chave e testar a restauração |
| B. Cópia manual | Sem automação | Depende de lembrar |
| C. Nenhuma | Sem esforço | Perda total com um `down -v` ou falha de disco |

Falta definir por quanto tempo guardar as cópias e quanta perda é aceitável. Na opção A, perde-se até um dia.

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
