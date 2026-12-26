# Desenvolvimento

**Ainda não há nada para compilar ou executar.** Os comandos de build entram aqui com o esqueleto do backend.

## Ambiente

| Ferramenta | Necessária para | Observação |
|---|---|---|
| Git | Tudo | Branch principal: `main` |
| JDK 21 | Backend proposto | — |
| Maven | Backend proposto | Pelo Wrapper; sem instalação global |
| Docker com Compose | Banco local e testes | Ver abaixo |
| Node.js LTS | Frontend proposto | Só na etapa 3; as linhas 24 e 26 são LTS |

### Acesso ao Docker

Os testes de integração precisam de acesso ao daemon. As opções no Linux são:

| Opção | Vantagens | Desvantagens |
|---|---|---|
| Docker sem root (*rootless*) | Mais seguro | Configuração adicional |
| Entrar no grupo `docker` | Simples | Equivale a dar root ao usuário |
| `sudo` a cada uso | Nada muda no sistema | Incômodo e ruim para o Testcontainers |

A escolha altera o sistema e cabe a quem desenvolve.

## Configuração

- Valores vêm de variáveis de ambiente; segredos em `.env` local, já ignorado.
- Perfis separados de desenvolvimento e produção; o de produção não tem valores padrão para segredos.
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
