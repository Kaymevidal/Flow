# Dependências

## Dependências encontradas

Declaradas em `backend/pom.xml`. As versões vêm do Spring Boot 4.2.1, exceto Bouncy Castle e ArchUnit, que ele não gerencia.

| Dependência | Versão | Uso |
|---|---|---|
| `spring-boot-starter-webmvc` | 4.2.1 | Servidor HTTP |
| `spring-boot-starter-actuator` | 4.2.1 | Verificação de saúde |
| `spring-boot-starter-jdbc` | 4.2.1 | Conexão com o banco (HikariCP 7.1.0) |
| `spring-boot-starter-flyway` | 4.2.1 | Migrações na partida |
| `spring-boot-starter-security` | 4.2.1 | Autenticação, CSRF e cabeçalhos (Spring Security 7.2.1) |
| `spring-boot-starter-session-jdbc` | 4.2.1 | Sessões no PostgreSQL (Spring Session 4.2.0) |
| `bcprov-jdk18on` | 1.87 | Argon2id, exigido pelo codificador do Spring Security |
| `flyway-database-postgresql` | 12.11.0 | Suporte do Flyway ao PostgreSQL |
| `postgresql` | 42.7.15 | Driver JDBC |
| `spring-boot-starter-webmvc-test` | 4.2.1 | Testes: JUnit 6.1.3, AssertJ, Mockito 5.24.0 |
| `archunit-junit6` | 1.5.1 | Testes de arquitetura |
| `testcontainers-junit-jupiter`, `testcontainers-postgresql` | 2.0.5 | Testes com PostgreSQL real |

O Maven Wrapper fixa o Maven 3.10.3 e confere o SHA-256 do pacote baixado.

### Interface

Declaradas em `frontend/package.json`, com versões exatas, e travadas em `package-lock.json`. Só `react` e `react-dom` chegam ao navegador.

| Dependência | Versão | Uso |
|---|---|---|
| `react`, `react-dom` | 19.3.1 | Interface |
| `vite`, `@vitejs/plugin-react` | 8.4.6, 6.4.0 | Build e servidor local |
| `typescript`, `@types/react`, `@types/react-dom` | 7.1.2, 19.3.4, 19.3.0 | Tipos |
| `tailwindcss`, `@tailwindcss/vite` | 4.3.5 | Estilos |
| `vitest`, `jsdom` | 5.1.2, 31.3.0 | Testes de tela |
| `@testing-library/react`, `dom`, `user-event` | 16.3.3, 10.4.2, 14.6.15 | Testes de tela |
| `playwright-core` | 1.66.1 | Testes no Chrome instalado |

O `.npmrc` do projeto impede que pacotes executem scripts ao instalar.

Não foram adicionados JPA, validação, OpenAPI nem SDK MCP: nada no código atual precisa deles.

## Avaliação

Inclui as já usadas e as candidatas, que só entram na etapa que precisar delas. Finalidade e alternativas estão em [STACK](STACK.md).

| Dependência | Versão | Licença | Manutenção | Transitivas e riscos |
|---|---|---|---|---|
| Spring Boot | 4.2.1 | Apache-2.0 | Ativa | Traz Framework 7.1.1, Jackson 3.1.9 e Tomcat 11.0.30. Exemplos de Boot 3 não valem diretamente |
| Spring Security | 7.2.1 (BOM) | Não verificada | Ativa | Configuração incorreta é o maior risco |
| Spring Data JPA | BOM 2026.1.1 | Não verificada | Ativa | Hibernate 7.4.18 (Apache-2.0) |
| Driver PostgreSQL | 42.7.15 (BOM) | BSD-2-Clause | Ativa | — |
| Flyway | 12.11.0 (BOM) | Apache-2.0 | Ativa | Não forçar 13.x sobre o BOM; PostgreSQL usa módulo próprio |
| springdoc-openapi | 3.3.1 | Apache-2.0 | Ativa | Fora do BOM: conferir a cada atualização do Boot |
| MCP Java SDK | 2.2.1 | MIT, segundo o README | Ativa | Reactor, SLF4J e anotações do Jackson 2.21, enquanto o Boot usa Jackson 3. Conferir a árvore no protótipo |
| JUnit | 6.1.3 (BOM) | EPL-2.0 | Ativa | Só testes |
| Mockito | 5.24.0 (BOM) | MIT | Ativa | Só testes |
| Testcontainers | 2.0.5 (BOM) | MIT | Ativa | Só testes; exige Docker |
| ArchUnit | 1.5.1 | Apache-2.0 | Ativa | Só testes |
| React | 19.3.1 | MIT | Ativa | — |
| TypeScript | 7.1.2 | Apache-2.0 | Ativa | Compatibilidade com lint não verificada |
| Tailwind CSS | 4.3.5 | MIT | Ativa | Só no build |
| Vite / Vitest | 8.4.6 / 5.1.2 | MIT | Ativa | Só desenvolvimento |
| jsdom, Testing Library | 31.3.0, 16.3.3 | MIT | Ativa | Só testes |
| playwright-core | 1.66.1 | Apache-2.0 | Ativa | Só testes; usa o Chrome instalado |

"Ativa" significa atividade recente no repositório ou lançamento recente. Em 2026-12-27, `npm audit` não apontou vulnerabilidades na interface. **As do backend não foram verificadas**: falta incluir uma ferramenta de análise, prevista com o CI.

## Serviços externos

| Serviço | Papel | Condição |
|---|---|---|
| ChatGPT e Claude | Clientes MCP | Contas e planos dos fornecedores; servidores remotos precisam ser alcançáveis ([MCP](MCP.md#alcance-de-rede)) |
| Provedor de modelos | Agente pessoal | Pendente ([PD-11](DECISIONS.md#pd-11)); pode ter custo |
| FreeLLMAPI | Gateway opcional | MIT; declara-se para experimentação, sem garantia de serviço; termos de cada provedor continuam valendo |

## Regras para adicionar

1. A necessidade é atual e a plataforma não a resolve.
2. Licença, manutenção e transitivas foram verificadas.
3. A versão segue o BOM quando ele a gerencia.
4. Este documento é atualizado na mesma mudança.
5. Dependência paga ou baseada em créditos exige aprovação expressa.
