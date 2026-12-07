# MEMÓRIA PERSISTENTE — DECISÕES ARQUITETURAIS (ADRs)

**Origem:** Histórico de Engenharia e Governança do Ecossistema  
**Data de Atualização:** 2026-12-06  
**Confiabilidade:** ALTA (Evidenciada em código e infraestrutura)

## ADR-001: Arquitetura Monorepo Multi-Superfície (v4.0.0)
- **Decisão:** Consolidar governança na raiz `F:\Apex_Gestor_APP` com scripts unificados (`npm run quality`), mantendo backend (`Apex-Gestordemo`) e cliente multi-plataforma (`Apex_Gestor`) sincronizados sob Husky e `lint-staged`.
- **Justificativa:** Garante que nenhuma alteração em Java, TypeScript ou SQL viole linters ou auditoria JPA antes do commit.

## ADR-002: Segregação de Funções (SoD) e RBAC Granular
- **Decisão:** Centralizar permissões em `ApexPermission.java` e recursos licenciáveis em `ApexFeature.java`, exigindo separação estrita entre Vendedor e Operador de Caixa (`SegregationOfDutiesViolationException`).
- **Justificativa:** Previne fraudes operacionais em lojas físicas e permite comercialização modular por plano.

## ADR-003: Memória Persistente Local em `.agents/memory/` vs. Claude-Mem CLI
- **Decisão:** Adotar estrutura determinística `.agents/memory/` nativa para o Google Antigravity IDE em vez de executar `npx claude-mem install --ide antigravity`.
- **Justificativa:** A inspeção estática do pacote `claude-mem@16.0.3` comprovou que o flag `--ide antigravity` mapeia para `antigravity-cli` (`agy`), exigindo runtime `bun` e os arquivos locais do plugin Claude Code (`~/.claude/plugins/marketplaces/thedotmack/.../worker-service.cjs`). O sistema `.agents/memory/` funciona nativamente no Antigravity IDE sem risco de bloquear `hooks.json`.

## ADR-004: Otimização de Contexto em Dupla Camada (Headroom MCP + RTK Token Pruner)
- **Decisão:** Combinar o **Headroom MCP Server** (`headroom-ai==0.45.0` em virtualenv Python 3.14 isolado) para compressão reversível (CCR) de JSON/logs com o **CLI Token Pruner** (`F:\ai-agent-engineering\scripts\token-pruner.mjs`) para filtragem de saídas de terminal.
- **Justificativa:** Redução comprovada de 49,15% a 85,29% em payloads estruturados e 66,55% em logs reais de testes frontend, com 100% de recuperação lossless via hash CCR.

## ADR-005: Isolamento Multi-Filial por CNPJ e Controle Hierárquico de Caixa (`V21`)
- **Decisão:** Cada `Filial` passa a carregar CNPJ/identidade fiscal própria (`uk_filial_empresa_cnpj`) e controle de acesso explícito em `usuario_filial`, com troca autenticada de contexto via `POST /api/auth/trocar-filial`, persistência de `filial_id` em `refresh_token` para preservar a filial ativa no refresh, e bloqueio de consolidação multi-CNPJ nos 5 módulos financeiros (incluindo criação/simulação/detalhe de Orçamento e Forecast multi-filial) para perfis não autorizados. O caixa passa a operar em 3 níveis (`CaixaOperacaoFilial`, `CaixaTerminal`, `CaixaSessao`), restringindo abertura/fechamento a `GERENTE`/`DONO`/`SYSADMIN`, exigindo conferência manual confirmada no fechamento, mantendo gaveta física separada de PIX/Cartão e proibindo auto-fechamento em logout ou inatividade.
- **Justificativa:** Garante isolamento fiscal e operacional entre filiais e elimina quebras silenciosas de caixa por perda de sessão.

## ADR-006: Importação Manual de NF-e XML com Conferência Prévia e Vínculo De-Para (`V22`)
- **Decisão:** Implementar fluxo em duas etapas (`pre-analisar` somente leitura + `efetivar` transacional único com `Idempotency-Key`), parser DOM protegido contra XXE, tabela `produto_fornecedor` para De-Para com fator de conversão e sinalização explícita `sefazVerificada = false` sem dependência de certificado digital A1 ou WebService SEFAZ.
- **Justificativa:** Preserva segurança XML, atomicidade estoque/custo/fornecedor/títulos a pagar e previsibilidade para evolução fiscal futura.

## ADR-007: Decomposicao Financeira com Dual-Mapping `/api/v1`, SQL Analitico e Equivalencia Preservada
- **Decisao:** Decompor os 7 God Services em colaboradores sob `com.apexgestor.financeiro.*`, introduzir `*AnaliticoRepository` read-only auditados (`:empresaId` + DTO projections) e versionar 34 controllers em `/api` + `/api/v1` com `/paginado` (`size<=100`).
- **Justificativa:** Reduz acoplamento e carga de RAM mantendo 100% de compatibilidade com consumidores existentes e equivalencia numerica validada (`AnalyticalSqlEquivalenceTests`).

## ADR-008: Nucleo Fiscal Hibrido (V26), Pagamentos/Comercial (V27) e PDV Offline Idempotente (V28)
- **Decisao:** Isolar emissao NF-e/NFC-e atras de `FiscalProviderPort` + cofre A1 AES-256-GCM, separar adaptadores sandbox de producao com fail-closed em `prod`, e adotar Outbox FIFO com `Idempotency-Key` e classificacao `OFFLINE_CAPABLE | ONLINE_ONLY | CONTINGENCY_CONDITIONAL`.
- **Justificativa:** Evita duplicidade fiscal/financeira, impede envio de simuladores em producao e respeita limites legais de contingencia offline por UF.

## ADR-009: Paridade `/api/v1`, Segregacao Orcamento vs. Rascunho vs. Venda (`V29`) e Impressao Unificada (Fase 4)
- **Decisao:** Expandir `SecurityConfig`, `RateLimitFilter`, `LicenseEnforcementFilter` e os controllers de autenticacao/privacidade para cobrir `/api` + `/api/v1` em igualdade estrita; registrar consentimento LGPD atomicamente em `AuthService.login()` + retenção via `LgpdRetentionJob` indexado (`V29`); separar Rascunho Local (IndexedDB/SQLite) != Orcamento Comercial (`/quotes` com `PUT` + alcada server-side sem baixa de estoque) != Venda (`converter-venda` idempotente via `VendaService.realizarVenda` preservando frete); e centralizar impressao Web/Desktop (`A4/80mm/58mm` `@media print`, OpenPDF e ESC/POS `GS ( k`) em `CommercialDocumentPrintService`.
- **Justificativa:** Fecha lacunas entre a especificacao da Fase 3 e a execucao real em runtime, elimina by-pass de `/api/v1/**`, garante auditabilidade LGPD e preserva `karma.conf.js` (`82/69/78/84`) e `JaCoCo` (`0.78/0.52`) como gates inviolaveis.


## Decisões Arquiteturais — Fase 4.1 (07/12/2026)

- **ADR-F41-01 — Angular `21.2.27` LTS (`v21-lts`) em vez de 20 ou 22:** Elimina 100% dos CVEs de produção (`0C/0H/0M/0L`) com suporte LTS até ~mai/2027 preservando TypeScript `~5.9.3`, Ionic `8.8.21`, Capacitor `8.6.3`, `provideZoneChangeDetection` explícito e suíte Karma (`431/431`) sem risco de quebra de TS 6.0 / Ionic 9 / Capacitor 9. Builders migrados para `@angular/build 21.2.32`, removidos `@angular/animations` e `@angular/platform-browser-dynamic`.
- **ADR-F41-02 — Auditoria transacional `REQUIRED` em fluxos quentes (`AuditTrailService` / `VendaService` / `CaixaService` / `CreditoClienteService`):** Substituiu `Propagation.REQUIRES_NEW` dentro de transações quentes com lock InnoDB, eliminando deadlock circular de pool HikariCP sob 100 VUs (`bf86543a`). `REQUIRES_NEW` mantido apenas para eventos que exigem persistência após rollback de rejeição de segurança.
- **ADR-F41-03 — QR Code ISO/IEC 18004 real no DANFE via ZXing `3.5.3` (Apache-2.0):** Substituiu gerador sintético em `DanfeRenderer.java` por PNG monocromático real (`QRCodeWriter`, `ErrorCorrectionLevel.M`, `MARGIN=4`) validado por decodificação automatizada com PDFBox + ZXing `MultiFormatReader`.
- **ADR-F41-04 — `ARC-07` Transferência atômica em 2 pernas e `V30`:** Lock `PESSIMISTIC_WRITE` em ordem crescente de `idProduto` + projeções pré-lock sem poluir cache L1 do Hibernate + estorno atômico com guarda `409 Conflict` + paridade H2/MySQL `V30`.
- **ADR-F41-05 — Resiliência de probe `/actuator/health` (`ApiReadinessService`):** Substituído `switchMap` por `exhaustMap` com cache TTL e timeout `8000ms`, isentando `/actuator/health` de `withCredentials` e headers customizados em `authInterceptor`/`traceInterceptor` e alinhando host loopback `127.0.0.1`.
