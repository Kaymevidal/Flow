# Estrutura de diretórios

## Atual

```text
Flow/
├── .gitignore
├── README.md
├── backend/
│   ├── pom.xml
│   ├── mvnw, mvnw.cmd, .mvn/wrapper/
│   └── src/
│       ├── main/java/io/github/kaymevidal/flow/
│       ├── main/resources/
│       │   ├── application.yaml
│       │   ├── application-local.yaml
│       │   └── db/migration/
│       └── test/java/io/github/kaymevidal/flow/
├── frontend/
│   ├── package.json, package-lock.json, vite.config.ts, tsconfig.json
│   ├── index.html, public/
│   ├── e2e/
│   └── src/
│       ├── api/
│       ├── session/
│       ├── tasks/
│       └── test/
├── infra/
│   ├── compose.yaml
│   └── .env.example
├── scripts/
└── docs/
    ├── *.md
    └── adr/
```

| Caminho | Por que existe |
|---|---|
| `README.md` | Entrada do projeto |
| `.gitignore` | Evita versionar segredos já no primeiro commit |
| `backend/` | Aplicação Spring Boot e seus testes |
| `backend/src/main/resources/application.yaml` | Configuração comum a todos os ambientes, sem padrão para o banco |
| `backend/src/main/resources/application-local.yaml` | Perfil `local`, que lê `infra/.env` |
| `backend/src/main/resources/db/migration/` | Migrações Flyway |
| `frontend/src/api/` | Única parte que fala com o backend: chamadas, CSRF, erros e tipos |
| `frontend/src/session/`, `frontend/src/tasks/` | Telas e estado de cada funcionalidade, com os testes ao lado |
| `frontend/src/test/` | Apoio aos testes de tela |
| `frontend/e2e/` | Testes no navegador, com backend e banco reais |
| `infra/` | PostgreSQL local em contêiner e modelo de variáveis |
| `scripts/` | Backup, restauração, verificação e o teste desses scripts |
| `docs/` | Documentação técnica e funcional |
| `docs/adr/` | Uma decisão por arquivo, com estado próprio |

Os módulos `identity`, `audit` e `tasks` ficam no pacote raiz, cada um com `domain`, `application` e `adapter`. Um pacote de módulo nasce com seu primeiro código. Testes terminados em `Test` rodam sem Docker; os terminados em `IT` precisam dele.

## Planejada

Evolução prevista. Cada pasta nasce com seu primeiro arquivo útil.

```text
Flow/
├── backend/
│   ├── pom.xml, mvnw, .mvn/
│   └── src/
│       ├── main/java/<pacote>/
│       │   └── <módulo>/            a partir da etapa 2
│       │       ├── domain/
│       │       ├── application/
│       │       └── adapter/     rest, mcp, persistence, conforme necessário
│       ├── main/resources/
│       │   ├── application.yaml
│       │   └── db/migration/
│       └── test/java/<pacote>/  unitários junto do módulo; integration/ e architecture/
├── frontend/
│   └── src/<funcionalidade>/
├── infra/                       produção depois da PD-15
├── scripts/
└── docs/
```

| Escolha | Motivo |
|---|---|
| Módulo primeiro, camada depois | O que muda junto fica junto |
| Um único projeto Maven | Limites verificados por teste; vários módulos Maven só se isso não bastar |
| Sem `utils`, `common` ou `shared` | Nomes sem responsabilidade definida acumulam acoplamento |
| `backend/` e `frontend/` separados | Builds e ferramentas diferentes |
| Configuração por ambiente | Valores padrão no repositório, segredos fora dele |

O pacote raiz é `io.github.kaymevidal.flow`. Os módulos estão em [ARCHITECTURE](ARCHITECTURE.md#módulos).
