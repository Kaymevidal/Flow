# ADR-0010 — Isolamento dos agentes de desenvolvimento

**Estado:** Proposta, para etapa futura ([PD-14](../DECISIONS.md#pd-14))

## Contexto
Agentes de desenvolvimento executarão código e comandos gerados por modelos.

## Problema
Impedir que um agente alcance credenciais, arquivos pessoais ou o trabalho de outro agente.

## Alternativas consideradas
| Alternativa | Vantagens | Desvantagens |
|---|---|---|
| Só Git worktree | Leve; separa alterações | Não é barreira de segurança: o processo ainda vê a máquina |
| **Worktree + contêiner sem privilégios** | Limita arquivos, rede, CPU e memória | Compartilha o kernel; exige configuração cuidadosa |
| Máquina virtual por execução | Isolamento mais forte | Mais lenta e pesada |

## Decisão
Recomenda-se uma branch e uma worktree por tarefa, dentro de contêiner sem privilégios, sem o socket do Docker, sem credenciais do desenvolvedor, com rede negada por padrão e limites de CPU, memória e tempo.

Uma worktree guarda metadados no repositório principal. Montar esse `.git` com escrita daria ao agente acesso a referências e hooks. A alternativa a avaliar no protótipo é um clone separado por tarefa.

## Consequências
- O componente que cria contêineres tem poder elevado e deve ficar fora do processo web.
- A integração das alterações é feita pelo orquestrador, com aprovação humana.
