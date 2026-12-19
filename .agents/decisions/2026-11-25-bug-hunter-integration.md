# REGISTRO FORMAL SEARCH-FIRST — INTEGRAÇÃO DA SKILL BUG HUNTER

**Data da Pesquisa e Avaliação:** 2026-11-25  
**Protocolo:** `search-first` (5 Etapas: Análise da Necessidade -> Pesquisa Interna -> Pesquisa Externa -> Avaliação Multi-Critério -> Decisão)

---

## Decisão 9: Auditoria Adversarial de Código e Detecção Comportamental de Defeitos (Bug Hunter)

```text
Necessidade: Integrar ao ecossistema Google Antigravity IDE uma camada independente de auditoria comportamental adversarial com três papéis separados (HUNTER -> SKEPTIC -> REFEREE), operação padrão estritamente somente leitura (SCAN), bloqueio permanente de execução autônoma (--autonomous) e commits automáticos (--auto-commit), suporte aos 7 modos operacionais (SCAN, PR_REVIEW, SECURITY_AUDIT, FULL_AUDIT, FIX_PLAN, FIX_APPROVED, REGRESSION_VERIFY), artefatos validados por JSON Schema em .bug-hunter/ e priorização especializada para a stack do Apex Gestor (Java 25, Spring Boot 4, Hibernate/JPA, MySQL 8.4/Flyway, Angular 19, Ionic 8, Capacitor 8, Electron 42).
Soluções pesquisadas:
  - Interno: skills code-review-excellence, security-review, audit-integrity, bug-reproduction-brief, bug-receipt, test-gap-audit, sql-code-review.
  - Externo: Repositório oficial codexstar69/bug-hunter (@codexstar/bug-hunter v3.2.1, commit b412f98, licença MIT).
Alternativas encontradas:
  1. Adoção direta sem adaptação (@codexstar/bug-hunter v3.2.1 via npx): Possui excelente pipeline determinístico (triage.cjs, JSON Schemas pré-compilados sem dependências runtime, evidência em cache endereçado por conteúdo e verificador híbrido shell:false), mas apresentou 3 incompatibilidades em Windows 11/NTFS durante execução da suíte de testes (EPERM em fsyncSync de diretório em bug-hunter-state.cjs e fix-lock.cjs; separadores invertidos '\' em triage.cjs; escape de barras em caminhos Windows em process-runner.cjs), além de não bloquear nativamente --autonomous e --auto-commit nem priorizar migrações .sql e identificadores de domínio em português.
  2. Construção do zero (BUILD): Desnecessária e contrária à Regra de Ouro do Search-First, pois o núcleo de esquemas, estado transacional, cache e orquestração de @codexstar/bug-hunter v3.2.1 já possui 40+ suítes de testes maduras.
  3. Adaptação cirúrgica auditada (ADAPT sobre @codexstar/bug-hunter v3.2.1): Corrigir os 3 pontos de portabilidade Windows 11/NTFS (61 testes centrais aprovados), estender source-config.cjs para .sql e vocabulário crítico do Apex Gestor, adicionar apex-policy-guard.cjs (bloqueio determinístico exit code 2 para --autonomous e --auto-commit + snapshot SHA-256 read-only) e apex-report-exporter.cjs (12 campos obrigatórios em .bug-hunter/findings.json e .bug-hunter/scan-report.md), instalando com manifesto SHA-256 (INTEGRITY.json) em ~/.gemini/config/skills/bug-hunter e F:\ai-agent-engineering\skills\bug-hunter.
Solução selecionada: @codexstar/bug-hunter v3.2.1 adaptado para Windows 11 / Google Antigravity IDE / Apex Gestor, instalado como skill gerenciada com verificação criptográfica SHA-256 (chain hash 00cf1790ad6de4ecc90ebeec27edbef22bccace71026c4daf2173c855bba54a8).
Justificativa: Zero dependências externas de runtime em produção, licença MIT compatível, Suítes executadas no Windows 11 / Node v24.16.0: 61 testes centrais (state, fix-lock, triage, render-report, schema-runtime, run-bug-hunter, world-class) + 29 testes de contrato/governança (freshness-contract, opt-c-control-plane, payload-guard, apex-governance) aprovados. A suíte upstream completa (382 testes) ainda possui falhas de portabilidade Windows em worktree-harvest, pr-scope, experiment-loop, opt-e-installer e prepublish-guard, fora do caminho SCAN, separação formal HUNTER/SKEPTIC/REFEREE validada por JSON Schema e garantias determinísticas de modo somente leitura.
Dependências: Nenhuma nova dependência npm/pip instalada em produção (utiliza exclusivamente módulos nativos do Node.js >= 22, já disponível em v24.16.0).
Riscos: Baixo. A superfície de rede restringe-se opcionalmente ao Context7 API quando acionado manualmente, priorizando-se o servidor MCP nativo context7 já ativo no Antigravity IDE; mutações autônomas e commits automáticos bloqueados por código.
Decisão: ADAPT
```
