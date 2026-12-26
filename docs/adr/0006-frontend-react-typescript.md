# ADR-0006 — Frontend em React e TypeScript

**Estado:** Proposta ([PD-02](../DECISIONS.md#pd-02))

## Contexto
O Flow precisa de interface para tarefas, planejamento e aprovação de propostas.

## Problema
Escolher uma abordagem interativa sem duplicar regras de negócio no cliente.

## Alternativas consideradas
| Alternativa | Vantagens | Desvantagens |
|---|---|---|
| **SPA React + TypeScript** | Adequada a interação rica; separação clara da API | Segundo ambiente de build |
| Next.js | Renderização no servidor | Segundo servidor; ganho pequeno em aplicação autenticada |
| Páginas pelo backend | Uma única stack | Organização flexível e arrastar/soltar ficam mais trabalhosos |

## Decisão
Recomenda-se SPA com React, TypeScript e Tailwind CSS. É necessária uma ferramenta de build; sugere-se Vite, que não constava das propostas anteriores.

## Consequências
- O backend vem primeiro; a pasta `frontend/` só nasce na etapa 3.
- Regras de negócio permanecem no servidor.
- A compatibilidade do TypeScript 7 com as ferramentas de lint deve ser testada antes de fixar a versão.
