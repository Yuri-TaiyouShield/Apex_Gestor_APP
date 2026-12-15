# Plano de Correções e Fechamento — Fase 4

- **Branch de Execução:** `feat/modernizacao-integral-apex-gestor`
- **Commit Consolidado Atual:** `14796312`
- **Política de Branches:** Nenhuma alteração enviada para remoto (`push`) nem mesclada em `main` antes da resolução explícita dos bloqueios mecânicos (`MERGE-01` e `SEC-F4-05`) e decisão do coordenador/repositório.
- **Legenda Oficial de Status:** `NAO INICIADO` | `EM INVESTIGACAO` | `EM IMPLEMENTACAO` | `EM TESTE` | `APROVADO` | `APROVADO COM RESSALVAS` | `BLOQUEADO` | `ADIADO PARA FASE FUTURA`

---

## Visão Geral das Ondas (Estado Final Consolidado)

| Onda | Escopo Executado & Commits | Status Final | Evidência Principal |
|---|---|---|---|
| **Onda 0 — Rediagnóstico & Triagem** | Auditoria read-only `41395b60`, triagem `12/12` `.bug-hunter/`, contratos front/back, sizing e hospedagem (`ba44b72d`, Board `#86..#89`) | **`APROVADO`** | `DIAGNOSTICO_FASE_4.md`, `BUG_HUNTER_TRIAGEM.md`, `PLANO_CORRECOES.md` |
| **Onda 1 — Segurança, Bug Hunter, LGPD & Contrato Fiscal** | `BUG-1..4, 6..10, 12`, `SEC-F4-01..04, 06`, `LGPD-GAP`, `V29` (`DECIMAL(19,2)` + `RefreshToken.version` + índice revogação), `FE-02/ARC-01` (`FiscalApiService`), `FE-12` (`registerPlugin`) (`713b035f`, `5171aa0c`) | **`APROVADO`** *(ressalva externa: `SEC-F4-05` Angular major upgrade)* | Backend `214/214`, Replay MySQL `V2..V29` ok, `384/384` specs, `11/11` `test:electron` |
| **Onda 2 — Comercial 17 Passos, Impressão Unificada & Contratos** | `PUT /orcamentos/{id}`, conversão idempotente real (`VendaService`), `/quotes`, botão orçamento PDV, cache offline PDV (`FE-03`), clamping (`FE-04`), `@media print` + modal + OpenPDF/ESC-POS (`FE-06/07`), `UnidadeMedidaController`, `EntregaIntegracaoListener`, `ApexBusinessMetrics` (`25614ed2`, `f6f0eabe`) | **`APROVADO COM RESSALVAS`** | `217/217` backend, `384/384` frontend, `0` budget warnings *(residuais `ARC-05/07` parcial e `DANFE-QR` ZXing PDF)* |
| **Onda 3 — QA, Cobertura & E2E** | Cobertura Karma acima de `82/69/78/84` (`3f6789fd`), JaCoCo gate `0.78/0.52` + `MySql84SchemaAndQueryIT` + `MySql84OperationalConcurrencyIT` (`1c9bcf73`), execução ao vivo Playwright E2E (`#136`) | **`APROVADO COM RESSALVAS`** | `423/423` Karma `EXIT 0`, `217/217` Maven `verify` + `5/5` MySQL ITs; E2E live rodado (`13/24` e `14/22`, com gaps reais reportados) |
| **Onda 4 — Infraestrutura, Observabilidade, Backup PITR & CI** | `INF-02..06`: `compose.prod.yaml` (`DB_SSL_MODE`, `APEX_TRUST_X_FORWARDED_PROTO`, `mem_limit: 1536m`), `Prometheus/alerts/8081`, drill `backup/restore/verify` em MySQL `8.4.9` com `--start-position` & `--skip-gtids`, `k6` payloads, `audit-no-secrets` tooling allowlist (`4bccb2e1`) | **`APROVADO`** | `17/17` `apex-infra`, `compose config` válido, drill PS1/SH PASS ao vivo em MySQL `8.4.9` |
| **Onda 5 — Review Independente & Fechamento dos 6 Apontamentos** | Auditoria independente (`#130`) + correção cirúrgica (`ed365800` / `#138`): `ORC-FRETE`, `ARC-06` (`/paginado` + movimentações), `ARC-05/08` (`cancelarVenda` fail-closed + troco líquido), `INF-02-DF` (`Dockerfile` `HEALTHCHECK`), `LGPD-SCAN` (`findByStatusAndRevogadoEmBefore`), `HYG-01` (`MySql84OperationalConcurrencyIT` em `requiredSuites`) + entrega dos 13 documentos, memória e `.docx` | **`APROVADO`** | Backend `220/220` PASS, Frontend `425/425` (`87.03/73.99/83.8/88.3`), `audit-no-secrets` & `audit-spring-data-jpa` PASS |
| **Onda 6 — Prontidão de Merge na `main`** | Reconciliação dos 15 conflitos contra `main` (`MERGE-01`), decisão `SEC-F4-05` (`@angular/*`) e fechamento dos achados E2E live (`X-Filial-Id`, NF-e E2E, `operational-flow`, `ERR_ABORTED`) | **`BLOQUEADO`** | Bloqueios objetivos: `git merge-tree main HEAD` (`15` conflitos) e `npm audit --omit=dev` (`4 high, 4 mod` -> `EXIT 1`) |
| **Fases Futuras (Fora do Escopo Atual)** | Suporte nativo iOS (`Fase C-iOS`), E-commerce B2C isolado (`Fase D`), PWA / App Links / Universal Links (`Fase E`) | **`ADIADO PARA FASE FUTURA`** | Documentado em `ROADMAP_MULTIPLATAFORMA.md` e `MATRIZ_HOMOLOGACAO.md` |
