# Changelog — Apex Gestor

Todas as mudanças relevantes da consolidação oficial `4.0.0` estão documentadas abaixo com base estrita no histórico verificado do repositório.

## [4.0.0] — Base Oficial Consolidada (2026-12-14)

### Consolidado na `main` (via PR #34)
- **Fundação & Stack:** Atualização para **Java 25**, **Spring Boot 4.0.10**, **Angular 21.2.27 LTS** (`0` CVEs em dependências de produção), **Ionic 8.8.21**, **Capacitor 8.6.3** e **Electron 42.0.1**.
- **Banco de Dados & Migrations:** Sequência Flyway pareada para H2 e MySQL 8.4 (`V2..V30`, `29` scripts), auditoria Hibernate Envers (`*_aud`), precisão `BigDecimal(15,4)` para estoque (`V25`) e `DECIMAL(19,2)` para forecast (`V29`).
- **Segurança & LGPD:** Autenticação JWT com denylist, cookies `HttpOnly`/`SameSite=Strict`, proteção CSRF, Bucket4j rate limiting, `75` permissões em `ApexPermission`, `8` features em `ApexFeature`, isolamento multi-filial por CNPJ (`ADR-005`), retenção LGPD (`LgpdRetentionJob`) e remediação de alertas CodeQL/SonarCloud.
- **Comercial, PDV, Caixa & Estoque:** Cadastros unificados em páginas próprias, PDV multiabas offline-first (IndexedDB + SQLite WAL + Outbox `V28`), Caixa hierárquico em 3 níveis (`V21`) com SoD e separação espécie vs. eletrônico (`BUG-5`), NF-e XML manual (`V22`), orçamentos `/quotes` com conversão idempotente, pagamentos PIX/TEF/CNAB/Crediário (`V27`) e `ARC-07` (`PERDA`, `AVARIA`, `TRANSFERENCIA` atômica sem deadlock e estorno `V30`).
- **Inteligência Financeira:** Motor determinístico com Plano de Contas, Centros de Custo (`V14`), DRE Gerencial de 17 linhas, Fluxo de Caixa e Conciliação (`V15`), Indicadores Gerenciais e `AdmCalcEngine` (`V16`), Orçamento Multi-Filial SoD (`V18`/`V20`) e Forecast com 7 métodos (`V19`/`V29`).
- **Núcleo Fiscal (`V26`):** Cofre A1 AES-256-GCM, builders NF-e/NFC-e 4.00, DANFE PDF com QR Code ISO/IEC 18004 via ZXing `3.5.3` e trava *fail-closed* em produção sem credenciais reais.
- **Higienização & CI/CD:** Remoção dos artefatos temporários `.bug-hunter/`, atualização de `.agents/memory/`, correção da condição de corrida em devolução parcial (`SalesHistoryPage` / `returns-and-credit.spec.ts`), correções de acessibilidade WCAG e workflows GitHub Actions (`main.yml`, `backend-ci.yml`, `security-sast.yml`, `deploy-release.yml`).

### Mantido Fora da Base 4.0 (Branches Dedicadas)
- **Logística Completa (`V31–V36`, `com.apexgestor.logistica`, `ADR-010`):** Preservada e isolada na branch `wip/logistica-expedicao-v31-v36` para desenvolvimento e homologação em PR futura.
- **Protótipo B2C v5.0 (`release/v5.0.0-enterprise-b2c-rbac-catalogo`):** Não integrado devido a colisões nas migrations `V5`/`V6` com a base 4.0.
- **Demo Cloud (`deploy/apex-gestor-demo-cloud`):** Preservada em branch paralela para referência futura de deploy em Cloudflare Pages / Render / TiDB.
