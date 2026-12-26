# Desenvolvimento


## Ambiente

| Ferramenta | Necessária para | Observação |
|---|---|---|
| Git | Tudo | Branch principal: `main` |
| JDK 21 | Backend | — |
| Maven | Backend | Pelo Wrapper (`./mvnw`); sem instalação global |
| Docker com Compose | Banco local e testes de integração | Ver abaixo |
| Node.js LTS | Frontend proposto | Só na etapa 3; as linhas 24 e 26 são LTS |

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

## Migrações

Ficam em `backend/src/main/resources/db/migration`, com nomes como `V2__descricao.sql`, e são aplicadas a cada partida. Não há comando separado. Uma migração já aplicada não é editada: cria-se outra. O histórico fica no schema `public`; objetos da aplicação devem ser criados com o nome completo, como `flow.nome_da_tabela`.

## Testes

```bash
./mvnw test      # sem Docker
./mvnw verify    # inclui integração; exige Docker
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
2. Trabalhar em branch curta, com mudança pequena.
3. Incluir testes e documentação na mesma mudança.
4. Registrar ADR se a decisão for relevante e difícil de reverter.
5. Revisar antes de integrar.

Convenção de commits e CI ainda não foram definidos.
