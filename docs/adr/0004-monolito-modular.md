# ADR-0004 — Monólito modular

**Estado:** Aceita (aprovada pelo responsável em 2026-12-26)

## Contexto
Projeto novo, sem código, com um desenvolvedor e vários contextos: tarefas, planejamento, memória, agentes, integrações.

## Problema
Separar responsabilidades sem pagar cedo o custo operacional de um sistema distribuído.

## Alternativas consideradas
| Alternativa | Vantagens | Desvantagens |
|---|---|---|
| Monólito sem limites | Início rápido | Acoplamento crescente |
| **Monólito modular** | Uma implantação, transações locais, limites testáveis | Exige disciplina verificada por testes |
| Microsserviços | Escala e implantação independentes | Rede, consistência distribuída e operação sem necessidade atual |

## Decisão
Adotar um monólito modular organizado por contexto de negócio, com domínio, aplicação e adaptadores em cada módulo. Módulos conversam por interfaces públicas, sem acessar tabelas alheias.

A execução de agentes de desenvolvimento é a exceção prevista: roda em processos isolados por segurança, não por escala ([ADR-0010](0010-isolamento-dos-agentes-de-desenvolvimento.md)).

## Consequências
- A aprovação e a alteração cabem em uma transação local.
- Os limites precisam de testes de arquitetura desde o primeiro módulo.
- Um módulo só vira serviço com motivo concreto registrado em novo ADR.
