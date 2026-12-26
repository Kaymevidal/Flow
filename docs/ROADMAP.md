# Roadmap

**Ordem proposta, sem datas.** Cada etapa entrega algo utilizável e só começa com suas pendências resolvidas.

| Etapa | Entrega | Pendências | Concluída quando |
|---|---|---|---|
| **0. Fundação** | Documentação; repositório Git; licença; ADRs decididos | [PD-13](DECISIONS.md#pd-13) | Há repositório e decisões registradas |
| **1. Esqueleto** | Backend inicial, banco, migração, login, auditoria, testes de arquitetura, CI | [PD-01](DECISIONS.md#pd-01), [PD-03](DECISIONS.md#pd-03), [PD-04](DECISIONS.md#pd-04) | Um comando compila e testa tudo |
| **2. Tarefas** | Tarefas e projetos por REST | [PD-07](DECISIONS.md#pd-07) | RF-01 a RF-08 atendidos na API |
| **3. Interface** | Uso diário pelo navegador | [PD-02](DECISIONS.md#pd-02) | O Flow é utilizável sem IA |
| **4. Propostas e MCP** | Mecanismo de aprovação; leitura e propostas por MCP | [PD-05](DECISIONS.md#pd-05), [PD-09](DECISIONS.md#pd-09), [PD-10](DECISIONS.md#pd-10) | ChatGPT e Claude consultam e propõem; os testes de aprovação passam |
| **5. Agente pessoal** | Planejamento, conflitos e sugestões por texto | [PD-08](DECISIONS.md#pd-08), [PD-11](DECISIONS.md#pd-11) | RF-09 a RF-13 e RF-16 atendidos |
| **6. Memória e áudio** | Memória revisável; entrada por áudio | [PD-06](DECISIONS.md#pd-06), [PD-12](DECISIONS.md#pd-12) | RF-14 e RF-15 atendidos |
| **7. Desenvolvimento assistido** | Um implementador e um revisor, isolados | [PD-14](DECISIONS.md#pd-14) | Uma alteração simples percorre o fluxo com aprovação humana |

## Por que esta ordem

- O produto precisa ser útil sem IA antes de receber IA.
- O mecanismo de aprovação vem antes de qualquer agente.
- MCP vem antes do agente próprio: valida contexto e propostas usando modelos que você já acessa, sem custo de provedor no Flow.
- O desenvolvimento assistido é o item mais arriscado e depende de todos os anteriores.

## Situação da etapa 0

- [x] Auditoria e documentação
- [x] Repositório Git
- [ ] Licença
- [ ] Decisão sobre os ADRs 0004 a 0007
