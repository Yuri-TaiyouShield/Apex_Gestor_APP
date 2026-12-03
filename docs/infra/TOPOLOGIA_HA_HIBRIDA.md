# Topologia de Alta Disponibilidade (HA) e Arquitetura Híbrida (Cloud + PDV Local-First)

Este documento define a arquitetura de produção recomendada para o **Apex Gestor** em varejo SMB e mid-market com múltiplas filiais: alta disponibilidade pragmática na nuvem (sem complexidade desnecessária de Kubernetes) combinada com continuidade operacional offline-first nos pontos de venda (PDV) das lojas.

## 1. Visão Arquitetural

```mermaid
flowchart TB
    subgraph Lojas["Camada de Loja (PDV Local-First)"]
        PDV_D["PDV Desktop (Electron + SQLite WAL)"]
        PDV_M["PDV Mobile (Android Capacitor + Keystore)"]
        HW["Impressora ESC/POS, Gaveta, Balanca, Pinpad TEF"]
        PDV_D --- HW
    end

    subgraph Edge["Borda & Terminacao TLS"]
        CF["Cloudflare / Load Balancer + WAF"]
        CADDY["Caddy TLS Edge (HTTP->HTTPS 301, HSTS, ACME)"]
        CF --> CADDY
    end

    subgraph App["Camada de Aplicacao Stateless (2+ Instancias)"]
        API1["backend-api #1 (JVM ContainerSupport, 1024m)"]
        API2["backend-api #2 (JVM ContainerSupport, 1024m)"]
        NGX["web-client / web-staff (Nginx unprivileged + limit_req)"]
        REDIS["Valkey / Redis (Cache distribuido & Rate-limit opcional)"]
        CADDY --> NGX
        CADDY --> API1
        CADDY --> API2
        API1 --> REDIS
        API2 --> REDIS
    end

    subgraph Data["Camada de Dados & Continuidade"]
        MYSQL_P["MySQL 8.4 Primary (GTID + Binlog PITR + TLS)"]
        MYSQL_R["MySQL 8.4 Read Replica (DRE, Forecast, Balanco, Relatorios)"]
        S3["Object Storage S3 / R2 (Backups AES-256-GCM + Binlogs)"]
        MYSQL_P -->|"Replicacao Assincrona GTID"| MYSQL_R
        MYSQL_P -->|"backup-mysql + binlog PITR"| S3
    end

    subgraph Obs["Observabilidade"]
        OTEL["OTel Collector"]
        PROM["Prometheus + Alertmanager"]
        GRAF["Grafana Dashboards"]
        API1 --> OTEL
        API2 --> OTEL
        PROM -->|"/actuator/prometheus (rede interna)"| API1
        PROM -->|"/actuator/prometheus (rede interna)"| API2
        PROM --> GRAF
    end

    PDV_D -->|"HTTPS + X-Trace-Id + Idempotency-Key"| CF
    PDV_M -->|"HTTPS + X-Trace-Id + Idempotency-Key"| CF
    API1 -->|"Leitura/Escrita Transacional"| MYSQL_P
    API2 -->|"Leitura/Escrita Transacional"| MYSQL_P
    API1 -.->|"Consultas Analiticas Read-Only"| MYSQL_R
    API2 -.->|"Consultas Analiticas Read-Only"| MYSQL_R
```

## 2. Camada Cloud (Central ERP e Consolidação Multi-Filial)

### 2.1 Borda e Segurança de Transporte
- **Cloudflare / LB + Caddy (`infra/caddy/Caddyfile`):** terminação TLS 1.2/1.3 com certificados Let's Encrypt automáticos, redirecionamento HTTP->HTTPS `301`, HSTS (`max-age=31536000; includeSubDomains; preload`), bloqueio externo estrito de `/actuator/prometheus` e `/actuator/metrics`.
- **Nginx (`Apex_Gestor/nginx.conf.template`):** serve os artefatos estáticos Angular sem privilégios (`UID 101`), aplica headers CSP/X-Frame-Options/Referrer-Policy e rate limiting na borda para `/api/auth/` (`429`).

### 2.2 Backend Stateless Escalável Horizontalmente
- **2+ réplicas de `backend-api`:** sem estado em sessão HTTP (JWT stateless + MDC `traceId` via `RequestTraceFilter`).
- **Coordenacao de tarefas agendadas e Outbox:** o Transactional Outbox utiliza locks no banco (`SELECT ... FOR UPDATE SKIP LOCKED` / controle otimista) ou lock distribuído para garantir que workers em múltiplas instâncias não processem o mesmo evento duas vezes.
- **Memória JVM previsível:** `JAVA_TOOL_OPTIONS` configurado com `-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=40.0 -XX:+ExitOnOutOfMemoryError -XX:+HeapDumpOnOutOfMemoryError` coerente com `mem_limit: 1024m`.

### 2.3 Banco de Dados: Primary + Read Replica + PITR
- **MySQL 8.4 Primary:** recebe todas as transações OLTP (vendas, caixa, estoque com lock pessimista, contas a pagar/receber, emissão fiscal). Opera com `infra/mysql/my-pitr.cnf` (`gtid_mode=ON`, `enforce_gtid_consistency=ON`, `binlog_format=ROW`, `sync_binlog=1`, `innodb_flush_log_at_trx_commit=1`) e transporte TLS (`sslMode=VERIFY_IDENTITY`).
- **MySQL 8.4 Read Replica:** absorve leituras analíticas pesadas (DRE Gerencial, Fluxo de Caixa projetado, Balanço Patrimonial, Forecast Estratégico, Indicadores e exportações contábeis), evitando contenção de I/O e CPU no nó transacional do PDV.
- **RPO <= 5 min / RTO <= 30 min:** snapshots diários comprimidos e criptografados (`AES-256-GCM`) combinados com binary logs replicados para S3/Cloudflare R2 (`scripts/backup-mysql.{sh,ps1}` e `scripts/restore-mysql.{sh,ps1}`), validados periodicamente via `scripts/verify-backup-restore.{sh,ps1}`.

## 3. Camada de Loja: PDV Híbrido Local-First (Online + Contingência Offline)

Para operação contínua de lojas físicas mesmo diante de queda de link WAN/ISP:

| Operação | Modo Online | Modo Offline (Queda de Internet) | Reconciliação ao Reconectar |
|---|---|---|---|
| **Catálogo, preços, promoções e clientes** | Cache sincronizado em delta periódico | Leitura imediata no armazenamento local (`SQLite WAL` no Desktop / armazenamento seguro no Mobile) | Atualiza delta de versão e invalida preços obsoletos |
| **Venda PDV e recebimento em caixa local** | Commit síncrono na API + baixa imediata de estoque | Persistido localmente com `Idempotency-Key` UUIDv4 na fila Outbox local | Replay ordenado e idempotente para `/api/pdv/sync`; conflitos de estoque geram alerta operacional sem perda de venda |
| **Documento Fiscal (NFC-e modelo 65)** | Autorização SEFAZ síncrona | Emissão em **contingência offline NFC-e** conforme regra da UF (tpEmis=9) com DANFE NFC-e impressa localmente | Transmissão automática das NFC-e em contingência dentro do prazo legal da SEFAZ |
| **NF-e 55, DRE consolidado, aprovação SoD, estorno remoto** | Disponível | **Bloqueado explicitamente** na UI (operações que exigem autoridade central ou SEFAZ online) | Executado após restabelecimento da conexão |

## 4. Evolução Pragmática por Porte de Operação

1. **Estágio 1 (1–5 lojas, VPS único endurecido):** `compose.yaml` + `compose.prod.yaml` (`--profile tls`) + `compose.observability.yaml` (`--profile observability`), com backup criptografado para S3/R2 a cada 24h e sync de binlogs a cada 5 min.
2. **Estágio 2 (5–30 lojas, HA sem K8s):** 2 nós de aplicação atrás de Cloudflare/LB + Managed MySQL 8.4 (Primary + Standby + Read Replica) + Managed Redis/Valkey + PDV Desktop SQLite WAL nas lojas.
3. **Estágio 3 (30+ lojas / multi-região):** promove orquestração gerenciada (ECS/Nomad/K8s) mantendo exatamente os mesmos containers SHA-256, probes `/actuator/health/{liveness,readiness}`, métricas Prometheus/OTel e contratos idempotentes de PDV.
