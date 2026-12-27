# Stack tecnológica

**Em uso** indica o que está no código. **Aprovada** indica decisão tomada, ainda sem uso. O restante é proposto.

Versões consultadas em 2026-12-26 no Maven Central, registro npm, endoflife.date e documentação oficial. As avaliações de desempenho são qualitativas; nada foi medido neste projeto.

## Resumo

| Tecnologia | Camada | Versão de referência | Situação | Quando entra |
|---|---|---|---|---|
| Java | Backend | 21 | Em uso | Etapa 1 |
| Spring Boot | Backend | 4.2.1 | Em uso | Etapa 1 |
| Maven (Wrapper 3.4.0) | Build | 3.10.3 | Em uso | Etapa 1 |
| Spring Security | Entrada | 7.2.1 (BOM) | Em uso | Etapa 2 |
| PostgreSQL | Persistência | 18.7 | Em uso | Etapa 1 |
| Flyway | Persistência | 12.11.0 (BOM) | Em uso | Etapa 1 |
| Spring Session JDBC | Persistência | 4.2.0 (BOM) | Em uso | Etapa 2 |
| Spring Data JPA | Persistência | 2026.1.1 (BOM do Spring Data) | Proposta; `JdbcClient` atende por enquanto | Sem previsão |
| Jakarta Validation | Entrada | Hibernate Validator 9.1.6 (BOM) | Proposta | Etapa 2 |
| OpenAPI / Swagger | Entrada | springdoc 3.3.1 | Proposta | Etapa 2 |
| JUnit e Testcontainers | Testes | 6.1.3 e 2.0.5 (BOM) | Em uso | Etapa 1 |
| ArchUnit | Testes | 1.5.1 | Em uso | Etapa 2 |
| Mockito | Testes | 5.24.0 (BOM) | Em uso | Etapa 2 |
| React, TypeScript, Tailwind CSS | Apresentação | 19.3.1, 7.1.2, 4.3.5 | Em uso | Etapa 3 |
| Vite e Node.js | Build da interface | 8.4.6 e 24 LTS | Em uso | Etapa 3 |
| Vitest, Testing Library e jsdom | Testes | 5.1.2, 16.3.3 e 31.3.0 | Em uso | Etapa 3 |
| playwright-core | Testes | 1.66.1 | Em uso | Etapa 3 |
| MCP | Integração | 2026-07-28 e 2025-11-25 | Protocolo a considerar: confirmado. Versões: propostas | Etapa 4 |
| MCP Java SDK | Integração | 2.2.1 | Proposta | Etapa 4 |
| Docker e Compose | Infraestrutura | sem versão fixada | Em uso | Etapa 1 |

"BOM" indica a versão gerenciada pelo Spring Boot 4.2.1. Ela prevalece sobre a última publicada.

## Backend

### Java 21
- **Finalidade e motivo:** linguagem do backend; versão LTS aceita pelo Boot 4.2.
- **Alternativas:** Java 25 (LTS mais recente), Kotlin, TypeScript.
- **Vantagens / desvantagens:** tipagem, maturidade e threads virtuais / mais verboso.
- **Desempenho:** bom em carga contínua; inicialização e memória acima de Node ou Go.
- **Manutenção:** LTS. **Custo:** nenhum com distribuições OpenJDK.

### Spring Boot
- **Finalidade e motivo:** configuração, injeção de dependências e HTTP com versões testadas em conjunto.
- **Alternativas:** Quarkus, Micronaut.
- **Vantagens / desvantagens:** ecossistema e documentação / muita convenção implícita.
- **Desempenho:** suficiente para o uso previsto; inicialização de segundos.
- **Manutenção:** suporte aberto da 4.2 até 2027-12-31. **Custo:** nenhum; suporte estendido é pago e desnecessário.

### Spring Security
- **Finalidade e motivo:** autenticar pessoas e agentes e separar escopos.
- **Alternativas:** filtros próprios (não recomendados), provedor de identidade externo.
- **Vantagens / desvantagens:** padrões seguros e OAuth 2 / curva de aprendizado.
- **Desempenho:** custo pequeno por requisição. **Manutenção:** acompanha o Boot. **Custo:** nenhum.

### Spring Data JPA
- **Finalidade e motivo:** persistir agregados e controlar versão otimista, útil às propostas.
- **Alternativas:** Spring Data JDBC (mais simples e explícito), jOOQ, JdbcClient.
- **Vantagens / desvantagens:** produtividade / carregamento implícito e consultas N+1.
- **Desempenho:** exige atenção às consultas. **Manutenção:** acompanha o Boot. **Custo:** nenhum.
- **Observação:** fica restrito ao adaptador. Spring Data JDBC é alternativa séria se o modelo continuar pequeno.

### Jakarta Validation
- **Finalidade e motivo:** validar formato na entrada. Regras de negócio ficam no domínio.
- **Alternativas:** validação manual.
- **Vantagens / desvantagens:** declarativa e padronizada / tentadora para regras que não são de formato.
- **Desempenho:** irrelevante. **Manutenção:** baixa. **Custo:** nenhum.

### Maven
- **Finalidade e motivo:** build previsível; pelo Wrapper, sem instalação global.
- **Alternativas:** Gradle.
- **Vantagens / desvantagens:** convencional / XML extenso e menos flexível.
- **Desempenho:** builds maiores tendem a ser mais lentos que no Gradle com cache. **Manutenção:** baixa. **Custo:** nenhum.

## Frontend

### React
- **Finalidade e motivo:** interface interativa de organização e aprovação.
- **Alternativas:** Vue, Svelte, Angular, páginas do servidor.
- **Vantagens / desvantagens:** ecossistema e relevância no portfólio / exige escolher bibliotecas auxiliares.
- **Desempenho:** adequado, com atenção ao tamanho do pacote. **Manutenção:** atualizações frequentes do ecossistema. **Custo:** nenhum.

### TypeScript
- **Finalidade e motivo:** tipar a interface e os contratos da API.
- **Alternativas:** JavaScript com JSDoc.
- **Vantagens / desvantagens:** erros antecipados / etapa de compilação.
- **Desempenho:** sem efeito em execução. **Manutenção:** a série 7 é recente; testar ferramentas antes de fixar. **Custo:** nenhum.

### Tailwind CSS
- **Finalidade e motivo:** estilo consistente a partir de tokens.
- **Alternativas:** CSS Modules, biblioteca de componentes.
- **Vantagens / desvantagens:** rapidez e pouco CSS / marcação carregada.
- **Desempenho:** gera só o CSS usado. **Manutenção:** exige componentes para evitar repetição. **Custo:** nenhum; o Tailwind Plus é pago e não é necessário.

### Ferramentas
- **Vite** compila a interface e, no uso local, a serve e repassa as chamadas ao backend. **Vitest** aproveita a mesma configuração.
- **playwright-core** controla o Chrome já instalado; não baixa navegadores.
- Não há biblioteca de rotas, de estado nem de componentes: duas telas não justificam.

## Banco de dados

### PostgreSQL
- **Finalidade e motivo:** fonte persistente de dados, com transações e restrições.
- **Alternativas:** SQLite, MySQL, MongoDB.
- **Vantagens / desvantagens:** integridade e recursos / um serviço a operar.
- **Desempenho:** muito acima da necessidade prevista. **Manutenção:** versão 18 até 2030-11-14; backup é responsabilidade do projeto. **Custo:** nenhum localmente.

### Flyway
- **Finalidade e motivo:** versionar o esquema com SQL revisável.
- **Alternativas:** Liquibase; geração automática pelo Hibernate (inadequada para produção).
- **Vantagens / desvantagens:** simples / reversão automática não está na edição gratuita.
- **Desempenho:** só na inicialização. **Manutenção:** baixa. **Custo:** núcleo Apache-2.0; edições pagas dispensáveis.

## APIs e integrações

### REST
- **Finalidade e motivo:** atender a interface web com HTTP simples.
- **Alternativas:** GraphQL, RPC.
- **Vantagens / desvantagens:** simples e testável / pode exigir mais de uma chamada por tela.
- **Desempenho:** adequado. **Manutenção:** contrato versionado quando houver consumidor externo. **Custo:** nenhum.

### OpenAPI / Swagger
- **Finalidade e motivo:** contrato legível e base para tipos do frontend.
- **Alternativas:** Spring REST Docs; contrato escrito à mão.
- **Vantagens / desvantagens:** documentação próxima do código / anotações em excesso.
- **Desempenho:** irrelevante; desativar a interface em produção. **Manutenção:** springdoc 3.3.1 foi compilado com Boot 4.2.0. **Custo:** nenhum.

### Model Context Protocol
- **Finalidade e motivo:** padrão aceito por ChatGPT e Claude.
- **Alternativas:** integração específica para cada produto.
- **Vantagens / desvantagens:** um servidor para vários clientes / protocolo muda rápido.
- **Desempenho:** a latência do modelo domina. **Manutenção:** alta; ver [ADR-0009](adr/0009-mcp-versoes-e-sdk.md). **Custo:** protocolo livre; disponibilidade depende dos planos dos produtos e a exposição remota pode ter custo.

### MCP Java SDK
- **Finalidade e motivo:** implementar o protocolo sem escrevê-lo do zero.
- **Alternativas:** Spring AI (usa este SDK), implementação própria.
- **Vantagens / desvantagens:** SDK do projeto MCP e poucas dependências / suporte moderno recente.
- **Desempenho:** sem impacto esperado relevante. **Manutenção:** ativa. **Custo:** nenhum.

### Acesso a modelos
Pendente ([PD-11](DECISIONS.md#pd-11)). Opções: cliente HTTP do Spring com um adaptador compatível com OpenAI (menos dependências, recomendado para começar) ou Spring AI 2.1.1 (muitos provedores, mais superfície).

## Testes

| | JUnit | Mockito | Testcontainers |
|---|---|---|---|
| Finalidade e motivo | Executar testes | Simular portas | PostgreSQL real nos testes |
| Alternativas | TestNG | Implementações falsas | H2, banco compartilhado |
| Vantagens | Padrão no Java | Conciso | Fiel à produção |
| Desvantagens | Poucas | Uso excessivo prende o teste à implementação | Exige Docker |
| Desempenho | Rápido | Rápido | Segundos por contêiner; reutilizar na suíte |
| Manutenção e custo | Baixa; nenhum | Baixa; nenhum | Baixa; nenhum |

Acréscimo sugerido: **ArchUnit** 1.5.1, para verificar limites. Spring Modulith 2.2.0 faz isso com mais recursos, mas ArchUnit basta no início.

## Infraestrutura

### Docker e Docker Compose
- **Finalidade e motivo:** banco local reproduzível, testes e futura distribuição.
- **Alternativas:** Podman, PostgreSQL instalado no sistema.
- **Vantagens / desvantagens:** ambiente uniforme / acesso ao daemon equivale a privilégio de root.
- **Desempenho:** pouco impacto em Linux. **Manutenção:** atualizar imagens. **Custo:** Docker Engine é livre; o Docker Desktop tem termos comerciais e não é necessário no Linux.

## Compatibilidade verificada

| Combinação | Resultado |
|---|---|
| Spring Boot 4.2 com Java 21 | Compatível (17 a 27) |
| Spring AI 2.1.x com Boot 4.2.x | Compatível, segundo a documentação |
| Spring AI 2.1.1 com MCP SDK 2.2.1 | É a versão declarada |
| Spring Modulith 2.2.0 | Compilado com Boot 4.2.0 e ArchUnit 1.5.1 |
| Boot 4.2.1, Java 21 e Maven 3.10.3 | Executado neste projeto: compila, testa e inicia |
| Flyway 12.11.0, driver 42.7.15 e PostgreSQL 18.7 | Executado neste projeto: conecta e migra |

As combinações com Spring AI, MCP e Modulith não foram executadas neste projeto.
