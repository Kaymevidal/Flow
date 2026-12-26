# ADR-0009 — Versões do MCP e SDK

**Estado:** Proposta ([PD-10](../DECISIONS.md#pd-10))

## Contexto
A revisão 2026-07-28 do MCP rompeu com as anteriores: removeu sessões e o handshake `initialize`; cada requisição declara sua versão. Revisões até 2025-11-25 usam `initialize`.

## Problema
Um servidor só moderno falha com clientes antigos, e um só antigo falha com clientes modernos. As versões aceitas pelos produtos variam:

- A documentação do Claude cita a 2026-07-28 para elicitação e, para autorização, segue especificações até 2025-11-25.
- A documentação do ChatGPT cita SSE e HTTP com streaming. A revisão exata aceita **não foi verificada**.

## Alternativas consideradas
| Alternativa | Vantagens | Desvantagens |
|---|---|---|
| Só 2026-07-28 | Sem estado; mais simples | Pode excluir clientes |
| Só 2025-11-25 | Compatível com clientes atuais | Já nasce defasado |
| **As duas** | Maior compatibilidade | Dois caminhos para testar |

SDK: o MCP Java SDK direto (menos dependências, mais configuração) ou o Spring AI (integração pronta com Spring; superfície maior). O Spring AI 2.1.1 usa o mesmo SDK 2.2.1 e requer Boot 4.2.

## Decisão
Recomenda-se aceitar 2026-07-28 e 2025-11-25, com Streamable HTTP para clientes remotos e stdio para locais, usando o MCP Java SDK 2.2.x. Antes de fixar, fazer um protótipo descartável com os clientes reais; se a configuração manual pesar, reconsiderar o starter do Spring AI.

## Consequências
- Não usar Roots, Sampling e Logging do protocolo, já descontinuados, nem o transporte HTTP+SSE.
- O suporte moderno do SDK é recente (2.2.0, de 2026-11-16) e vive em pacote separado; ele fica restrito ao adaptador.
- A versão antiga é removida quando os clientes usados deixarem de precisar dela.
