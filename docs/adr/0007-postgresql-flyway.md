# ADR-0007 — PostgreSQL e Flyway

**Estado:** Aceita (aprovada pelo responsável em 2026-12-26)

## Contexto
Tarefas, propostas e auditoria são relacionais e precisam de transações.

## Problema
Garantir integridade e evolução controlada do esquema, com execução local gratuita.

## Alternativas consideradas
| Alternativa | Vantagens | Desvantagens |
|---|---|---|
| **PostgreSQL** | Transações, restrições, JSON, licença livre | Exige um serviço em execução |
| SQLite | Sem servidor | Concorrência de escrita limitada; menos integrado ao Spring |
| MongoDB | Documentos flexíveis | Relações e restrições mais fracas para este domínio |

Migrações: Flyway (SQL puro) ou Liquibase (mais formatos e rollback descritivo, mais complexidade).

## Decisão
Recomenda-se PostgreSQL 18 com Flyway e migrações em SQL.

- A versão 19 saiu em 2026-11-19; a documentação do Flyway consultada declara verificação até a 18.
- A 17 também serve, tem suporte até 2029-11-08.
- O Flyway deve seguir o BOM do Spring Boot (12.11.0), não a última versão publicada (13.15.0).

## Consequências
- Testes de integração usam PostgreSQL real.
- Migrações aplicadas não são editadas.
- Busca vetorial para a memória não é decidida aqui: não há necessidade demonstrada.
