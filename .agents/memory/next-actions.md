# MEMÓRIA PERSISTENTE — PRÓXIMAS AÇÕES RECOMENDADAS

**Origem:** Planejamento Técnico e Roadmap do Ecossistema  
**Data de Atualização:** 2026-11-26  
**Confiabilidade:** ALTA

## Próximos Passos Prioritários

1. **Atualização Incremental Contínua do Mapa Arquitetural:**
   - Após cada lote de alterações em `F:\Apex_Gestor_APP`, executar `node F:\ai-agent-engineering\scripts\understand-project.mjs --project F:\Apex_Gestor_APP --incremental` para manter `.ua/knowledge-graph.json` e `.agents/architecture/impact-analysis.md` sincronizados.
2. **Ativação Opcional do Perplexity MCP:**
   - Caso deseje habilitar pesquisa externa via API Perplexity no Antigravity IDE, definir a variável de ambiente de usuário `PERPLEXITY_API_KEY` e habilitar o plugin instalado em `C:\Users\ancan\.gemini\config\plugins\perplexity-mcp\mcp_config.json` (ou consultar o template em `F:\ai-agent-engineering\mcp\perplexity-mcp.example.json`).
3. **Revisão Periódica do Task Observer:**
   - Executar `node F:\ai-agent-engineering\scripts\task-observer-cli.mjs scan` ao final das sessões de desenvolvimento para revisar observações abertas e aprovar melhorias nas skills.
4. **Evolução Funcional do Apex Gestor (Roadmap v2-admCalc e Fiscal):**
   - Utilizar a skill `search-first` antes de selecionar bibliotecas para integração fiscal (NFC-e/NF-e) ou cálculo financeiro avançado.
5. **Deliberação Humana sobre Achados do Bug Hunter (`.bug-hunter/findings.json`):**
   - Avaliar e autorizar explicitamente quais dos 10 bugs confirmados na homologação `SCAN` (`BUG-2` a `BUG-10` e `BUG-12`) devem seguir para `FIX PLAN` / `FIX APPROVED`, além de deliberar sobre a diretriz de governança RBAC/LGPD de `BUG-1` (`ADMIN_MASTER` vs. redefinição direta de senha de `GERENTE`).
6. **Ajuste Fino de Performance e Agendamento de Entregas (Próxima Onda):**
   - Avaliar ajuste de `initial` budget ou lazy loading adicional no `Apex_Gestor` e iniciar desenho do módulo dedicado de agendamento/roteirização de entregas sobre `observacao_entrega`.
