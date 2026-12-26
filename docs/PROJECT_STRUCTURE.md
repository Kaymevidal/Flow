# Estrutura de diretórios

## Atual

```text
Flow/
├── .gitignore
├── README.md
└── docs/
    ├── *.md
    └── adr/
```

| Caminho | Por que existe |
|---|---|
| `README.md` | Entrada do projeto |
| `.gitignore` | Evita versionar segredos já no primeiro commit |
| `docs/` | Documentação técnica e funcional |
| `docs/adr/` | Uma decisão por arquivo, com estado próprio |

**Não há pastas de código.** A stack não foi aprovada, e diretórios vazios sugeririam uma implementação inexistente (além de não serem versionados pelo Git).

## Planejada

Válida se os ADRs 0004 a 0007 forem aceitos. Cada pasta nasce com seu primeiro arquivo útil.

```text
Flow/
├── backend/                     etapa 1
│   ├── pom.xml, mvnw, .mvn/
│   └── src/
│       ├── main/java/<pacote>/
│       │   └── <módulo>/
│       │       ├── domain/
│       │       ├── application/
│       │       └── adapter/     rest, mcp, persistence, conforme necessário
│       ├── main/resources/
│       │   ├── application.yaml
│       │   └── db/migration/
│       └── test/java/<pacote>/  unitários junto do módulo; integration/ e architecture/
├── frontend/                    etapa 3
│   └── src/<funcionalidade>/
├── infra/                       etapa 1: compose de desenvolvimento; produção depois da PD-15
├── scripts/                     só quando houver tarefa repetida que o build não cubra
└── docs/
```

| Escolha | Motivo |
|---|---|
| Módulo primeiro, camada depois | O que muda junto fica junto |
| Um único projeto Maven | Limites verificados por teste; vários módulos Maven só se isso não bastar |
| Sem `utils`, `common` ou `shared` | Nomes sem responsabilidade definida acumulam acoplamento |
| `backend/` e `frontend/` separados | Builds e ferramentas diferentes |
| Configuração por ambiente | Valores padrão no repositório, segredos fora dele |

O nome do pacote raiz está em aberto. Os módulos estão em [ARCHITECTURE](ARCHITECTURE.md#módulos).
