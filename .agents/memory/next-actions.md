# MEMÓRIA PERSISTENTE — PRÓXIMAS AÇÕES RECOMENDADAS

**Origem:** Planejamento Técnico e Roadmap do Ecossistema  
**Data de Atualização:** 2026-12-06  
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

## Proximos Passos Pos-Fase 4 (Desbloqueio `main` e Piloto)

7. **Reconciliar `main` -> `feat/modernizacao-integral-apex-gestor` (`MERGE-01`):** Resolver os 15 conflitos preservando o hardening e testes de `HEAD` (decidindo explicitamente sobre o job `pages-web-client` e removendo instrucoes inseguras de deploy academico).
8. **Resolver `SEC-F4-05` (`@angular/* <=19.2.25`):** Executar `ng update` para versao LTS suportada pelo Ionic 8 (`20.x`/`22.x`) em branch de dependencias ate `npm --prefix Apex_Gestor audit --omit=dev --audit-level=high` zerar sem quebrar `test:coverage`.
9. **Fechar Bloqueios E2E & Pre-Piloto em Loja:** Implementar validacao de `X-Filial-Id` no backend (`multifilial-isolation`), ajustar `nfe-xml-import` / `operational-flow` e resiliencia do `ApiReadinessService`/Playwright, substituir `desenharMatrizQrVisual` por ZXing no PDF (`DANFE-QR`), fechar residuais `ARC-05/07` (estorno eletronico caixa, `PERDA`/`AVARIA`, transferencia destino, troca/devolucao) e adicionar `electron-updater` + homologacao fisica (ESC/POS, balanca, TEF, A1/CSC).
10. **Provisionar Credenciais e Observabilidade no Ambiente Piloto:** Injetar `APEX_JWT_SECRET`, `APEX_PRIVACY_HASH_PEPPER`, `APEX_FISCAL_MASTER_KEY`, `APEX_BACKUP_ENCRYPTION_KEY`, `APEX_PROMETHEUS_BEARER_TOKEN` (ou porta `8081`), `DB_SSL_MODE=VERIFY_IDENTITY` com CA gerenciada, storage S3/R2 para backups PITR e executar `k6` em staging.


## Próximas Ações — Pós-Fase 4.1 (07/12/2026)

1. **Aprovação humana para push e abertura de PR Draft:**
   - Garantir que os `51` arquivos externos não commitados (`V31/V32/logistica`) permaneçam fora do commit/push (ou movidos para branch própria).
   - Confirmar estratégia para os `4` commits locais de `main` (`a78e8f7d`) vs `origin/main` (`00036415`), já incluídos em `integration/reconcile-main-fase-4-1`.
   - Executar `git push -u origin integration/reconcile-main-fase-4-1` e `gh pr create --base main --head integration/reconcile-main-fase-4-1 --draft --body-file docs/modernizacao/FASE_4_1/RELATORIO_EXECUTIVO_FASE_4_1.md`.
2. **Validar 100% verde dos workflows remotos na PR** (`main.yml`, `backend-ci.yml`, `security-sast.yml`) antes da revisão humana e merge na `main`.
3. **Fase 5 (Otimização de Escala + Homologação Comercial Piloto):**
   - Implementar agregação SQL / cache nos relatórios gerenciais (DRE/Fluxo de Caixa) para sustentar >10k vendas/mês abaixo de `1.500ms` p95 e reduzir pressão de heap.
   - Executar homologação externa com certificado A1/CSC SEFAZ, PSP PIX real, TEF/Pinpad e hardware físico de PDV.
   - Planejar saneamento das `39` vulnerabilidades *dev-only* (build/Karma) e manter folga no budget inicial de `1.25 MB`.
