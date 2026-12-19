# Infraestrutura, Observabilidade, Backup/PITR e Estudo de Hospedagem — Fase 4

- **Branch:** `feat/modernizacao-integral-apex-gestor` (`14796312`)
- **Commits:** `4bccb2e1` (Onda 4 Infra) + `ed365800` (Review Fixes `INF-02-DF` & `HYG-01`)

---

## 1. Correções Aplicadas de Infraestrutura, Container e CI

| ID | Correção Implementada | Evidência de Validação |
|---|---|---|
| **INF-02 & INF-02-DF** | `compose.prod.yaml` ajustado com `mem_limit: 1536m` e override de `JAVA_TOOL_OPTIONS` no healthcheck; **`Apex-Gestordemo/Dockerfile:54-57`** corrigido para invocar `env JAVA_TOOL_OPTIONS="-XX:InitialRAMPercentage=2.0 -XX:MaxRAMPercentage=5.0"` no `HEALTHCHECK` standalone do `HealthProbe` (evitando OOM em Railway/Render por herdar `40%` da RAM). | `docker compose ... config`, `apex-infra.test.mjs` (`17/17`), `ed365800` |
| **INF-03 & Métricas Reais** | `compose.observability.yaml` e `infra/observability/prometheus/{prometheus.yml,alerts.yml}` atualizados com suporte a `APEX_PROMETHEUS_SCRAPE_TARGET`, `APEX_PROMETHEUS_BEARER_TOKEN[_FILE]`, histogramas HTTP/Hikari, rotas reais (`/api(/v1)?/(fiscal/notas|nfs).*`, `/api(/v1)?/pdv/sync.*`) e alerta `ApexJvmGcPauseHigh`. `ApexBusinessMetrics` instrumentado no backend (`MeterRegistry` real: `apex_pdv_sync_failures_total`, `apex_fiscal_failures_total`, `apex_orcamento_convertido_total`, `apex_db_deadlocks_total`). *(Nota operacional `#130`: sem token ou porta `8081` configurados, scrape padrão em `:8080/actuator/prometheus` recebe `401` pelo RBAC `SYSADMIN`/`ADMIN_MASTER`.)* | `4bccb2e1`, `25614ed2`, `#130` |
| **INF-04** | `compose.prod.yaml` separa `DB_SSL_MODE=REQUIRED` (default em container com certificado auto-assinado) vs. `VERIFY_IDENTITY` (documentado para MySQL gerenciado com CA montada) e habilita `APEX_TRUST_X_FORWARDED_PROTO=true` no profile `tls` atrás do Caddy. | `4bccb2e1` |
| **INF-05 (Backup/PITR)** | `scripts/verify-backup-restore.{ps1,sh}` corrigido removendo `GRANT ... TO '$dbUser'@'%'` cego em `root@localhost`; `backup-mysql.{ps1,sh}` grava `binlogFile`/`binlogPosition` no `.manifest.json`; `restore-mysql.{ps1,sh}` lê posição do manifesto, suporta prefixo `binlog.*` e `mysql-bin.*` e aplica `--start-position` + `--skip-gtids` no PITR. | **Drill ao vivo PASS em MySQL `8.4.9`** (`PS1 -UseLocalMySql` e `SH --local-mysql`: `2` tabelas, `5` linhas, AES-256-GCM + SHA-256, `0` DBs residuais) |
| **INF-06 & HYG-01** | `tests/load/k6/*.js` atualizados com `acceptedPrivacyTerms`, `consentVersion`, `clienteId`, `condicaoPagamentoId` e `/api/v1/vendas`; CI (`.github/workflows/main.yml`) inclui `MySql84SchemaAndQueryIT` e `MySql84OperationalConcurrencyIT` em `requiredSuites`, remove job duplicado `e2e-pdv-stock-envers`, bloqueia `GPL-*-or-later` e executa `verify-backup-restore.sh --ephemeral-container`. *(Obs.: binário `k6` não está instalado na estação Windows local, mantendo carga k6 validada por revisão estática/CI).* | `4bccb2e1`, `ed365800` |

---

## 2. Footprint Real de Recursos & Dimensionamento por Ambiente

- **API Java 25 / Spring Boot 4 / Hibernate 7 / Envers / OpenPDF:** `512–900 MB` RSS em regime estável, picos de `1.1–1.3 GB` em DRE/PDF/XML; `1–2 vCPU`.
- **MySQL 8.4 + Binlog ROW:** `512 MB` (dev) | `1.5–2 GB` (piloto) | `4–8 GB` (produção).
- **Edge (Nginx + Caddy TLS) / Observability (Prometheus + Grafana):** `~128 MB` edge | `~1.3 GB` observability (opcional).

| Ambiente | App / Edge | Banco de Dados (MySQL 8.4) | Armazenamento & Extras |
|---|---|---|---|
| **Dev Local** | `2 vCPU / 4 GB` (compartilhado) | MySQL local ou container `512 MB` | Volumes locais |
| **Test / Staging** | `2 vCPU / 4–8 GB` | Container ou instância `1–2 GB` | Backup drill automatizado |
| **Piloto (1–5 lojas, <=30 usuários)** | `4 vCPU / 8 GB` (API + Nginx + Caddy) | MySQL Gerenciado `2 vCPU / 4 GB` + PITR | Bucket S3 / Cloudflare R2 off-site criptografado |
| **Produção (5–30 lojas, 30–150 usuários)** | 2x API stateless (`2–4 vCPU / 4–8 GB` cada) + LB/Caddy | MySQL HA Primary/Standby (`2–4 vCPU / 8 GB` + PITR) | Redis/Valkey `1 GB` (denylist/rate-limit distribuído) + S3/R2 + OTel/Prometheus |

---

## 3. Comparativo Oficial de Hospedagem (Preços On-Demand Referência 2025/2026)

| Provedor | Configuração de Referência | Custo Est. (USD/mês) | Região Brasil | Prós & Contras para o Apex Gestor |
|---|---|---|---|---|
| **Hetzner Cloud** | `CX32` (4 vCPU/8 GB/80 GB) / `CPX31` (4 vCPU/8 GB/160 GB) | `~$7.50` (EU) / `~$18–$20` | Não (EU/US) | Melhor custo/benefício para **Staging/VPS**. Sem MySQL gerenciado nativo nem baixa latência Brasil. |
| **Oracle Cloud (OCI)** | Ampere A1 Flex ARM + MySQL HeatWave (`Vinhedo/SP`) | `~$0.01/OCPU-hr` (+ Free Tier limitado) | **Sim (`Vinhedo/SP`)** | Excelente para **PoC/Staging no Brasil**; Always Free sujeito a capacidade; produção exige conta paga. |
| **DigitalOcean** | Droplet `4 vCPU / 8 GB` (`$48`) + Managed MySQL (`$15–$60`) | `~$85–$110` | Não (`US-East ~110ms`) | Melhor simplicidade operacional e custo previsível para **Piloto SMB** caso latência US-East seja aceitável. |
| **AWS (`sa-east-1`)** | EC2 `t4g.medium` (`~$24.50`) + RDS `db.t4g.medium` (`~$48–$55`; Multi-AZ ~2x) | `~$120–$260` | **Sim (`São Paulo`)** | **Padrão ouro para produção LGPD no Brasil**, RDS PITR maduro e rede local; custo ~25–35% maior vs `us-east-1`. |
| **GCP (`southamerica-east1`)** | `e2-medium` (`~$24.50`) + Cloud SQL MySQL (`~$50–$120+`) | `~$100–$240` | **Sim (`São Paulo`)** | Alternativa sólida em SP com rede premium; exige atenção a egress e disco SSD Cloud SQL. |
| **Azure (`brazilsouth`)** | VM `B2s/B2ms` + MySQL Flexible Server `B2s` (`~$49.64` base) | `~$100–$220` | **Sim (`São Paulo`)** | Recomendado para clientes corporativos já integrados ao ecossistema Microsoft / Entra ID. |
