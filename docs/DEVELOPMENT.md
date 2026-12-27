# Desenvolvimento


## Ambiente

| Ferramenta | Necessária para | Observação |
|---|---|---|
| Git | Tudo | Branch principal: `main` |
| JDK 21 | Backend | — |
| Maven | Backend | Pelo Wrapper (`./mvnw`); sem instalação global |
| Docker com Compose | Banco local e testes de integração | Ver abaixo |
| Node.js 24 LTS | Interface | 24.15 ou mais novo, ou 26; ver abaixo |
| Google Chrome | Testes no navegador | Usa o instalado em `/usr/bin/google-chrome` |

### Node.js

O pacote do Debian 13 traz a versão 20, antiga demais. O Node pode ficar só na pasta do usuário: baixe o arquivo `linux-x64` em [nodejs.org](https://nodejs.org/dist/latest-v24.x/), confira o SHA-256 com o `SHASUMS256.txt` da mesma página e extraia em `~/.local/opt`. Depois, em cada terminal, ou no `~/.bashrc`, ajuste a versão e execute:

```bash
export PATH="$HOME/.local/opt/node-v24.24.0-linux-x64/bin:$PATH"
```

### Acesso ao Docker

Os testes de integração precisam de acesso ao daemon. As opções no Linux são:

| Opção | Vantagens | Desvantagens |
|---|---|---|
| Docker sem root (*rootless*) | Mais seguro | Configuração adicional |
| Entrar no grupo `docker` | Simples | Equivale a dar root ao usuário |
| `sudo` a cada uso | Nada muda no sistema | Incômodo e ruim para o Testcontainers |

A escolha altera o sistema e cabe a quem desenvolve.

## Banco de dados local

```bash
cp infra/.env.example infra/.env      # defina FLOW_DATABASE_PASSWORD
docker compose -f infra/compose.yaml up -d --wait
docker compose -f infra/compose.yaml down
```

`down` preserva os dados. Com `-v`, ele também **apaga o volume** e tudo o que houver no banco. A senha é gravada quando o volume é criado: mudá-la depois no `.env` não altera a do banco. Se a porta 5432 estiver ocupada, ajuste `FLOW_DATABASE_PORT`.

## Aplicação

Em `backend/`:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

O perfil `local` lê `../infra/.env`, então o comando precisa partir de `backend/`. Para executar o pacote sem esse perfil, defina as variáveis no ambiente:

```bash
./mvnw package
java -jar target/flow-backend-0.1.0-SNAPSHOT.jar
```

Verificação: `curl http://127.0.0.1:8080/health/readiness`. A aplicação **não inicia sem o banco**, porque as migrações rodam na partida. Se ele cair depois, a aplicação continua no ar e `readiness` responde 503.

Para criar a conta, recuperar o acesso, fazer backup ou restaurar, veja [OPERATION](OPERATION.md).

## Interface

Com o backend no ar, em `frontend/`:

```bash
npm ci                             # na primeira vez e quando as dependências mudarem
npm run build && npm run preview   # uso diário
npm run dev                        # desenvolvimento, com atualização automática
```

Abra <http://localhost:5173>. O Vite serve a interface e repassa `/session`, `/tasks` e `/health` ao backend, de modo que o navegador vê uma única origem e o CORS continua fechado. Os dois modos usam a mesma porta: rode um por vez.

| Variável | Padrão |
|---|---|
| `FLOW_FRONTEND_PORT` | `5173` |
| `FLOW_BACKEND_URL` | `http://127.0.0.1:8080` |

## Migrações

Ficam em `backend/src/main/resources/db/migration`, com nomes como `V2__descricao.sql`, e são aplicadas a cada partida. Não há comando separado. Uma migração já aplicada não é editada: cria-se outra. O histórico fica no schema `public`; objetos da aplicação devem ser criados com o nome completo, como `flow.nome_da_tabela`.

## Testes

```bash
./mvnw test      # sem Docker
./mvnw verify    # inclui integração; exige Docker
```

Em `frontend/`:

```bash
npm run typecheck
npm test            # telas, sem backend
npm run test:e2e    # Chrome, backend e banco reais; exige Docker e ./mvnw package
```

Detalhes em [TESTING](TESTING.md).

## Configuração

| Variável | Obrigatória | Padrão |
|---|---|---|
| `FLOW_DATABASE_URL` | Sim, exceto no perfil `local` | No perfil `local`, o banco do Compose |
| `FLOW_DATABASE_USERNAME` | Sim | — |
| `FLOW_DATABASE_PASSWORD` | Sim | — |
| `FLOW_DATABASE_PORT` | Não; usada só pelo Compose e pelo perfil `local` | `5432` |
| `FLOW_SERVER_ADDRESS` | Não | `127.0.0.1` |
| `FLOW_SERVER_PORT` | Não | `8080` |
| `FLOW_ALLOWED_HOSTS` | Não; nomes aceitos no cabeçalho `Host`, separados por vírgula | `127.0.0.1,localhost` |

- Segredos ficam em `infra/.env`, já ignorado, ou no ambiente.
- Só existe o perfil `local`. A configuração base já serve a outros ambientes, sem padrão para segredos.
- Os logs são em texto. Para JSON estruturado, defina `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`, opção do próprio Spring Boot.
- O FreeLLMAPI é opcional e nunca pré-requisito para rodar o Flow ou seus testes.

## Padrões de código

- Aplicar SOLID, DRY e KISS a problemas reais; sem abstração antes do segundo uso concreto, exceto em fronteiras externas.
- Injeção por construtor; dependências visíveis.
- Nomes completos; métodos curtos com uma responsabilidade.
- Controladores e ferramentas MCP sem regra de negócio.
- Domínio sem acesso a banco, rede ou framework.
- Erros tratados explicitamente, nunca engolidos.
- Logs estruturados, sem segredos nem dados pessoais.

## Fluxo de mudança

1. Partir de um requisito de [REQUIREMENTS](REQUIREMENTS.md); se faltar definição, resolver a pendência antes.
2. Manter a mudança pequena, em `main` ou em branch de teste, conforme o [fluxo Git](#fluxo-git).
3. Incluir testes e documentação na mesma mudança.
4. Registrar ADR se a decisão for relevante e difícil de reverter.
5. Validar e revisar antes do commit em `main`.

CI ainda não foi definido; a validação é local.

## Fluxo Git

| Situação | Onde trabalhar |
|---|---|
| Implementação, correção ou documentação de rotina | Direto em `main` |
| Teste isolado, experimentação, prova de conceito ou mudança de risco | Branch separada |

- Alteração concluída e validada vira commit em `main` e é publicada em `origin/main`.
- Não criar branch para toda alteração rotineira.
- Uma branch de teste só entra em `main` depois de validada e por decisão deliberada.
- Não fazer force push nem reescrever histórico publicado (`rebase`, `commit --amend` ou `reset` sobre commits já enviados).
- Mensagens de commit convencionais: `feat:`, `fix:`, `test:`, `docs:`, `refactor:`.
- Não incluir coautoria automática do Claude: nenhuma linha `Co-Authored-By` gerada pela ferramenta.

### Identidade e autenticação

| Item | Configuração |
|---|---|
| Identidade | `Kaymevidal`, definida só no `.git/config` deste repositório |
| Configuração global do Git | Nenhuma; não usar `git config --global` |
| Assinatura de commits | Nenhuma, nem GPG nem SSH |
| Leitura (`fetch`) | HTTPS, sem credencial |
| Escrita (`push`) | SSH, com deploy key exclusiva de `Kaymevidal/Flow` |
| Chave privada | `~/.ssh/flow_deploy_ed25519`, protegida por passphrase |
| Chave pública | Cadastrada nas Deploy keys do repositório no GitHub, com permissão de escrita |

O `core.sshCommand` do repositório já seleciona a chave e valida o servidor por `~/.ssh/flow_known_hosts`. Os comandos abaixo usam essa configuração: não é preciso informar chave nem URL, nem alterar o remoto. A chave privada e a passphrase nunca entram no repositório, em logs ou em conversas com agentes.

Essa configuração não acompanha um novo clone. Para conferi-la:

```bash
git config --local --get-regexp '^(user|remote\.origin|core\.sshcommand)'
```

Antes do push, quem desenvolve carrega a chave no `ssh-agent`, por tempo limitado, e digita a passphrase no próprio terminal:

```bash
ssh-add -l                                  # lista as chaves carregadas
ssh-add -t 1h ~/.ssh/flow_deploy_ed25519    # carrega por uma hora
ssh-add -d ~/.ssh/flow_deploy_ed25519       # descarrega antes do prazo
```

Se `ssh-add` não encontrar o agente, inicie um com `eval "$(ssh-agent -s)"` no mesmo terminal que fará o push.

### Alteração de rotina em `main`

Todos os comandos desta seção e das seguintes partem da raiz do repositório.

1. Conferir a branch e o estado, e atualizar:

   ```bash
   git switch main
   git status -sb
   git fetch --prune origin
   git merge --ff-only origin/main
   ```

   Se o avanço direto for recusado, há commits locais e remotos divergentes: veja [Push recusado](#push-recusado).

2. Fazer a alteração e executar os testes:

   ```bash
   (cd backend && ./mvnw verify)    # exige Docker; veja Testes
   ```

   Se a mudança for só de documentação, basta revisar o texto e os links.

3. Criar o commit, escolhendo os arquivos pelo nome:

   ```bash
   git diff
   git add caminho/do/arquivo
   git diff --staged
   git commit -m "feat: descreve a mudança"
   ```

4. Publicar e [conferir a sincronização](#conferir-a-sincronização):

   ```bash
   git push origin main
   ```

### Branch de teste

1. Criar a partir de `main` atualizada (passo 1 acima). O prefixo `teste/` é só um exemplo:

   ```bash
   git switch -c teste/nome-curto
   ```

   Os commits seguem as mesmas regras de `main`.

2. Antes de integrar, com tudo em commit, trazer a `main` atual para a branch e testar o resultado combinado:

   ```bash
   git fetch --prune origin
   git merge origin/main
   (cd backend && ./mvnw verify)
   ```

3. Com os testes aprovados e a integração decidida, voltar para `main` e revisar o que vai entrar:

   ```bash
   git switch main
   git merge --ff-only origin/main
   git log --oneline main..teste/nome-curto
   git diff main...teste/nome-curto
   ```

4. Integrar e publicar:

   ```bash
   git merge --ff-only teste/nome-curto
   git push origin main
   git branch -d teste/nome-curto
   ```

   O `--ff-only` garante que `main` receba exatamente o estado testado. Se for recusado, `main` avançou: volte à branch e repita o passo 2.

Um experimento descartado não é integrado: basta voltar com `git switch main`.

### Conferir a sincronização

```bash
git fetch --prune origin
git status -sb
git rev-list --left-right --count main...origin/main
```

O esperado é `0  0`. O primeiro número conta commits só locais, ainda sem push; o segundo, commits só remotos.

### Push recusado

| Mensagem | Causa provável | O que fazer |
|---|---|---|
| `Permission denied (publickey)` | Chave não carregada no `ssh-agent` | Carregar com `ssh-add` e repetir |
| `Host key verification failed` | Servidor não confere com `flow_known_hosts` | Parar e comparar com as [impressões digitais do GitHub](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/githubs-ssh-key-fingerprints); não desativar a verificação |
| `non-fast-forward` ou `fetch first` | `origin/main` tem commits que faltam localmente | Integrar, testar e repetir o push, sem force |

Para integrar commits remotos quando as duas pontas divergiram:

```bash
git switch main
git fetch --prune origin
git log --oneline --left-right main...origin/main
git merge origin/main
(cd backend && ./mvnw verify)
git push origin main
```
