# Segurança

**Estado: login, sessão, isolamento por usuário e auditoria básica estão implementados.** As regras marcadas como confirmadas vêm da definição do projeto; os demais mecanismos são propostos.

## Implementado na etapa 1

| Controle | Como |
|---|---|
| Sem credenciais no repositório | Banco configurado por variáveis; `.env` ignorado; `.env.example` sem senha |
| Falha segura | A partida é interrompida se faltar uma variável do banco |
| Exposição mínima | Aplicação e PostgreSQL escutam só em `127.0.0.1` |
| Sem endpoints administrativos | Actuator negado por padrão; só `health`, em leitura e sem detalhes |
| Erros sem detalhes internos | Sem stack trace, mensagem ou exceção na resposta |
| Sem CORS | Nenhuma outra origem é autorizada |
| Banco protegido contra limpeza | `flyway clean` desativado |

## Implementado com identidade e tarefas

| Controle | Como |
|---|---|
| Acesso negado por padrão | Toda rota exige sessão, exceto a saúde e o login |
| Senha | Argon2id (19 MiB, 2 iterações, 1 via), de 15 a 128 caracteres |
| Sessão | No PostgreSQL; 8 horas de inatividade e 7 dias no total; identificador novo a cada login |
| Cookies | `Secure`, `SameSite=Strict`, sem `Domain`; o de sessão também é `HttpOnly` |
| CSRF | Token em toda alteração, inclusive ao entrar e sair |
| Tentativas de login | Após 5 falhas por e-mail, espera que dobra de 1 segundo a 15 minutos; no máximo 4 verificações simultâneas |
| Enumeração | Mesma resposta e mesmo custo para conta inexistente e senha errada |
| Isolamento | Toda consulta de tarefa usa usuário e identificador; tarefa alheia responde o mesmo 404 da inexistente |
| Auditoria | Só metadados, na mesma transação da alteração |
| *DNS rebinding* | Só responde aos nomes em `FLOW_ALLOWED_HOSTS` |
| Conta e recuperação | Só por comando local, com terminal interativo; sem rota, porta ou componente no servidor. A troca de senha, o fim das sessões e a auditoria são uma única transação |
| Backup | Fora do repositório, com permissão só para o dono e sem sessões; restauração só em banco novo ([OPERATION](OPERATION.md)) |
| Entrada | Documento JSON limitado a 200.000 bytes; campos desconhecidos recusados |

## Implementado com a interface

| Controle | Como |
|---|---|
| Uma única origem | O Vite serve a interface e repassa só `/session`, `/tasks` e `/health`; o CORS dele também está desligado |
| Nada guardado no navegador | Sem `localStorage` nem `sessionStorage`; a página não consegue ler o cookie de sessão; a senha nunca vai para a URL |
| CSRF | Token lido do cookie a cada alteração; uma recusa renova o token e repete uma única vez |
| Fim da sessão | Um 401 apaga as tarefas da memória e volta ao login. Ao voltar a uma aba, a sessão é conferida de novo |
| CSP | Em `npm run preview`, só recursos da própria origem e nenhum *frame*. Em `npm run dev` não há CSP, porque impediria a atualização automática |
| Autorização | Só no servidor; a interface não envia dono de registro |

## Limitações atuais

- A interface é servida pelo Vite, ferramenta de desenvolvimento, e só na própria máquina. Não deve ser exposta à rede.
- Outro programa da mesma máquina poderia ocupar o endereço alternativo de `localhost` (IPv4 ou IPv6) na porta da interface e se passar por ela.
- Se outra pessoa entrar em outra aba, a que continuar visível só percebe quando for ocultada e reaberta. Hoje só é possível criar uma conta.
- Um login com a senha antiga que ocorra no mesmo instante de `reset-password` pode manter sua sessão. Por isso a [recuperação](OPERATION.md#recuperar-o-acesso) pede o servidor parado.
- O arquivo de backup não é cifrado; só a permissão o protege.
- Quem alcança a aplicação e conhece o e-mail pode manter o login em espera, até 15 minutos por vez. Sessões abertas não são afetadas.
- Não há limite global de tentativas por período; cada falha grava um registro de auditoria.
- A auditoria não registra recusas por excesso de tentativas nem o fim de sessão por inatividade, e ainda não há descarte após 12 meses.
- A conta do banco pode alterar e apagar a auditoria, e quem gravar nas tabelas de sessão pode forjar uma sessão ([PD-23](DECISIONS.md#pd-23)).
- Senhas comuns ou vazadas ainda não são recusadas.
- Cookies `Secure` em `http://localhost` foram testados só no Chrome.
- Um `user_id` enviado no corpo da conclusão ou da reabertura é ignorado, porque essas rotas não leem o corpo.
- Qualquer programa da própria máquina alcança a aplicação e a porta do banco.
- A aplicação usa a conta administradora do contêiner, a mesma que aplica migrações. Separar as contas depende da [PD-23](DECISIONS.md#pd-23).
- Não há HTTPS, limite de requisições nem análise automática de vulnerabilidades.
- Se `FLOW_SERVER_ADDRESS` for alterado, senha e sessão trafegam na rede sem criptografia.
- Credenciais nunca devem ir dentro de `FLOW_DATABASE_URL`: a URL pode aparecer nos logs.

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

## Análise da etapa 2: identidade e segurança

**Estado: análise que orientou a implementação.** O que já existe está em [Implementado com identidade e tarefas](#implementado-com-identidade-e-tarefas); o restante continua proposto. As escolhas que dependem do responsável estão em [DECISIONS](DECISIONS.md#decisões-pendentes). Fontes externas consultadas em 2026-12-26.

### Modelo de usuários

Comparação para a [PD-04](DECISIONS.md#pd-04). Nas duas opções há autenticação.

| Aspecto | A. Pessoal, preparada para mais usuários | B. Multiusuário desde o início |
|---|---|---|
| Identidade | Tabela de usuários com uma conta | Cadastro, verificação de e-mail, bloqueio e exclusão de contas |
| Propriedade dos dados | Dono obrigatório em cada registro | Igual |
| Autorização | Filtro por dono, já testado com dois usuários | Igual, mais papéis administrativos |
| Sessões | Sessão ligada ao usuário | Igual, mais gestão por administrador |
| Isolamento | Exigido no código, sem terceiros expostos a uma falha | Uma falha expõe dados de terceiros |
| Migrações futuras | Só acrescentar tabelas de cadastro e recuperação | Nenhuma por esse motivo |
| Complexidade | Menor; sem envio de e-mail | Maior; e-mail, abuso de cadastro e obrigações legais sobre dados de terceiros |

**Recomendação: A.** O custo difícil de adiar é o dono em cada registro, e ele já está incluído. Cadastro e recuperação por e-mail podem ser acrescentados depois sem alterar os dados existentes.

### Identidade

| Tema | Proposta |
|---|---|
| Identificador | UUID gerado pelo Flow, imutável e nunca reutilizado. É a única referência usada por outras tabelas |
| Nome de exibição | Texto livre, editável, sem unicidade e sem uso em autorização |
| E-mail | Atributo editável, nunca chave. Unicidade garantida no banco, sem diferenciar maiúsculas ([PD-16](DECISIONS.md#pd-16)) |
| Credencial | Em tabela separada do perfil; só o hash, com algoritmo e parâmetros identificados para permitir troca ([PD-17](DECISIONS.md#pd-17)) |
| Senha | Mínimo de 15 caracteres, aceitar ao menos 64, sem regras de composição nem troca periódica, com recusa de senhas comuns ou vazadas |
| Primeira conta e recuperação | Sem senha padrão e sem cadastro público ([PD-18](DECISIONS.md#pd-18)) |
| Sessão | Novo identificador a cada login; encerramento no servidor; trocar a senha encerra as demais sessões ([PD-19](DECISIONS.md#pd-19)) |
| Enumeração | Mesma resposta e mesmo custo de hash para conta inexistente e senha errada; vale também para recuperação e cadastro, se existirem |
| Tentativas | Atraso crescente por conta e limite global, sem bloqueio permanente, que permitiria a terceiros trancar a conta. O limite global também contém o consumo de memória do hash |

Em acesso local, todas as requisições chegam de `127.0.0.1`: limitar só por endereço IP não distingue ninguém.

A identidade deve registrar o **tipo de ator** (pessoa ou agente) desde o início, pois o [ADR-0001](adr/0001-aprovacao-humana-obrigatoria.md) depende dessa distinção. Nenhuma credencial de agente é criada na etapa 2.

### Propriedade e autorização

1. **Dono obrigatório:** todo registro de dados pessoais tem `user_id` não nulo, com chave estrangeira para o usuário.
2. **Origem confiável:** o dono vem da sessão. Se a requisição trouxer um dono, ela é recusada.
3. **Verificação no caso de uso:** vale para REST e MCP ([ADR-0002](adr/0002-casos-de-uso-compartilhados.md)). Esconder um botão ou dado na interface não é controle.
4. **Consultas com dono:** a busca é por identificador **e** dono. A porta de persistência não oferece busca só por identificador.
5. **Relações do mesmo dono:** chave estrangeira composta (dono e identificador), para que o banco recuse, por exemplo, uma tarefa em projeto alheio.
6. **IDOR:** registro alheio e registro inexistente recebem o mesmo 404. O UUID dificulta a adivinhação, mas não substitui a verificação.

Reforço no próprio banco, com *row-level security*, está na [PD-20](DECISIONS.md#pd-20).

Testes negativos obrigatórios, com dois usuários, para cada recurso:

| Caso | Resultado esperado |
|---|---|
| Sem sessão, com sessão expirada ou encerrada | 401 |
| Ler, editar ou excluir registro alheio | 404, idêntico ao de inexistente, e nada muda |
| Associar registro próprio a um alheio | Recusado, e nada muda |
| Listar, buscar, contar e paginar | Nenhum dado nem total de outra pessoa |
| Enviar `user_id` no corpo | Recusado |

### Auditoria e logs técnicos

| | Auditoria | Log técnico |
|---|---|---|
| Responde | Quem fez o quê, quando e com qual resultado | Por que o sistema se comportou assim |
| Público | A pessoa dona dos dados | Quem opera o sistema |
| Onde | Tabela no banco, só com acréscimo | Saída da aplicação |
| Garantia | Gravada junto com a alteração; se falhar, a alteração é desfeita | Melhor esforço; pode ser perdido |
| Retenção | Definida como regra do produto | Curta, por rotação |

| Operação | Auditar | Observação |
|---|---|---|
| Login | Sim | — |
| Falha de autenticação | Sim | Transação própria. Não gravar o identificador digitado quando a conta não existe: pode ser uma senha no campo errado |
| Encerramento de sessão | Sim | Distinguir saída, expiração e revogação |
| Alteração ou recuperação de credencial | Sim | Nunca a credencial ou o hash |
| Criação, edição e exclusão de dados | Sim | Identificador e campos alterados, sem o conteúdo |
| Mudança de permissões | Sim | Valor anterior e novo |
| Operações de agentes (etapa 4 em diante) | Sim | Agente, canal, proposta e pessoa que aprovou |
| Leitura comum | Não | Volume alto e pouco valor; rever para leituras feitas por agentes |

Retenção e escopo estão na [PD-21](DECISIONS.md#pd-21). O grafo de módulos em [ARCHITECTURE](ARCHITECTURE.md#dependências-permitidas) não permite que `identity` use `audit`, o que impede auditar o login: ver [PD-22](DECISIONS.md#pd-22).

### Segurança operacional

| Tema | Situação atual | Proposta |
|---|---|---|
| Conta do banco | Uma só, administradora | Contas distintas para migrar e para operar; na auditoria, a de operação só lê e insere ([PD-23](DECISIONS.md#pd-23)) |
| Desenvolvimento e produção | Só há ambiente local | Credenciais próprias por ambiente, nunca copiadas; dados reais fora do desenvolvimento |
| Segredos | `infra/.env`, ignorado pelo Git | Manter, com permissão `600`; cofre ou segredos da plataforma se houver hospedagem ([PD-15](DECISIONS.md#pd-15)) |
| Cookie de sessão | Não existe | `HttpOnly`, `Secure`, `SameSite=Strict`, sem `Domain`; nenhum token em `localStorage`. Testar `Secure` sem HTTPS local nos navegadores usados |
| CSRF | Não se aplica, sem sessão | Token em toda alteração, inclusive no login e na saída |
| CORS | Nenhuma origem autorizada | Manter; interface e API na mesma origem |
| Cabeçalho `Host` | Não verificado | Aceitar só nomes esperados, contra *DNS rebinding* |
| Limite de requisições | Não existe | Login na etapa 2; demais rotas antes de qualquer exposição à rede |
| Cabeçalhos de segurança | Nenhum configurado | `nosniff`, proteção contra *frames*, `Referrer-Policy` e `Cache-Control: no-store` na API; CSP também onde a interface for hospedada; HSTS só com HTTPS |
| Backup | Manual e local, sem cifragem própria | Cópia cifrada fora do volume e teste de restauração antes de guardar dados reais ([PD-24](DECISIONS.md#pd-24)) |

- Cookies **não são isolados por porta** ([RFC 6265](https://www.rfc-editor.org/rfc/rfc6265#section-8.5)): outro serviço no mesmo endereço local pode receber o cookie do Flow, e `SameSite` não separa portas. Por isso o token CSRF é necessário mesmo em uso local.
- O Spring Security, ao ser adicionado, exige autenticação em todas as rotas por padrão. Os endpoints de saúde precisam de liberação explícita, e os testes atuais devem continuar passando.
- Backups contêm hashes e, conforme a [PD-19](DECISIONS.md#pd-19), sessões. Ao restaurar, encerrar todas as sessões.

Fontes: [NIST SP 800-63B-4](https://pages.nist.gov/800-63-4/sp800-63b.html) (senhas), [OWASP: armazenamento de senhas](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html) e [OWASP: sessões](https://cheatsheetseries.owasp.org/cheatsheets/Session_Management_Cheat_Sheet.html).
