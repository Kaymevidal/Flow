# Orquestração multiagente

**Estado: evolução futura (etapa 7), não implementada.** Os requisitos de isolamento e independência são confirmados; o mecanismo é proposto.

## Responsabilidades do orquestrador

Distribuir tarefas, conceder permissões, respeitar dependências, limitar recursos, acompanhar a execução e controlar a integração. É código determinístico: modelos sugerem a decomposição, mas não decidem permissões nem estados.

## Quem pode publicar e integrar

As restrições de Git deste documento valem para os **agentes automatizados da orquestração futura**, não para a pessoa que opera o projeto.

| Quem | Pode | Não pode |
|---|---|---|
| Operador humano | Fazer commits, push e merge, conforme o [fluxo Git](DEVELOPMENT.md#fluxo-git) | — |
| Agentes automatizados | Implementar, testar, revisar e preparar alterações, dentro das permissões e aprovações recebidas | Publicar alterações ou integrar branches por conta própria |

- Uma aprovação vale só para a ação, o conteúdo e o agente a que foi dada. Não é permanente, não se estende a outras tarefas e não se transfere a outro agente.
- Até a etapa 7, uma ferramenta assistida só faz commit ou push quando o operador pede isso expressamente na tarefa em curso. A decisão continua sendo do operador, e o pedido não autoriza as tarefas seguintes.

## Fluxo proposto

```mermaid
stateDiagram-v2
    [*] --> Planejada
    Planejada --> Autorizada: pessoa aprova plano e limites
    Autorizada --> Executando: dependências concluídas
    Executando --> Verificando: alteração entregue
    Executando --> Falhou: erro ou limite
    Verificando --> EmRevisao: testes passam
    Verificando --> Executando: correção, com limite de tentativas
    EmRevisao --> Executando: ajustes pedidos
    EmRevisao --> AguardandoPessoa: parecer favorável
    AguardandoPessoa --> Integrada: pessoa aprova
    AguardandoPessoa --> Rejeitada
    Falhou --> [*]
    Integrada --> [*]
    Rejeitada --> [*]
```

## Dependências e concorrência

- As tarefas formam um grafo sem ciclos; só inicia quem tem dependências concluídas.
- Há limite global de execuções simultâneas, com uma no início.
- Tarefas que tocam os mesmos arquivos não rodam em paralelo.
- Uma falha bloqueia as dependentes, não o restante.

## Contexto compartilhado

Cada agente recebe a descrição da tarefa, os critérios de aceite, os contratos e os arquivos necessários. Resultados circulam como artefatos registrados (diff, relatório de testes, parecer). O texto produzido por um agente é dado não confiável para o próximo.

## Isolamento

| Aspecto | Proposta |
|---|---|
| Código | Branch e cópia isolada por tarefa |
| Processo | Contêiner sem privilégios, sem acesso ao socket do Docker |
| Rede | Negada por padrão, com lista de destinos permitidos |
| Recursos | CPU, memória, disco e tempo máximos |
| Modelos | Limites de tokens e custo por tarefa e por dia |
| Credenciais | Nenhuma do desenvolvedor; chamadas ao modelo passam por intermediário do Flow |
| Git | Agentes automatizados não fazem push nem merge; ver [quem pode publicar](#quem-pode-publicar-e-integrar) |

**Uma worktree separa alterações, mas não é barreira de segurança.** Detalhes no [ADR-0010](adr/0010-isolamento-dos-agentes-de-desenvolvimento.md).

## Revisão independente

- Quem implementou não revisa nem aprova.
- O auditor roda em execução separada, sem a conversa do implementador, e vê requisito, diff e testes.
- O auditor não edita o código que avalia.
- Um conflito resolvido pelo integrador gera nova alteração e volta à revisão.
- Usar modelo diferente no auditor reduz erros correlacionados: desejável, não obrigatório.
- Parecer favorável não integra: a decisão final é humana.

## Aprovação humana obrigatória

Plano inicial e limites, integração, novas dependências, ampliação de rede ou permissões, migrações de banco, mudanças em segurança ou CI e qualquer operação remota.

## Auditoria

Por execução: tarefa, papel, modelo, versão das instruções, comandos, consumo, resultado, pareceres e aprovações. Segredos são removidos antes do registro.

## Condições para começar

Núcleo de tarefas estável, mecanismo de aprovação em uso, porta de modelos com limites e [PD-14](DECISIONS.md#pd-14) decidida. Convém avaliar antes se ferramentas existentes já atendem, em vez de construir tudo.
