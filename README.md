# Apex Gestor 4.0

Plataforma ERP, PDV e Gestão Comercial multiempresa e multi-filial voltada inicialmente ao varejo de materiais de construção no Brasil, construída com backend **Java 25 / Spring Boot 4.0.10**, persistência **MySQL 8.4** com **Flyway** (`V2..V30`) e clientes **Angular 21.2.27 LTS / Ionic 8.8.21 / Capacitor 8.6.3 / Electron 42.0.1**.

> **Versão da linha principal consolidada:** `4.0.0` (monorepo `Apex-Gestordemo` + `Apex_Gestor`).

---

## 1. O que é o Apex Gestor e qual problema resolve

O Apex Gestor unifica em uma única base multi-tenant e multi-CNPJ a operação comercial de loja (PDV, caixa com segregação de funções, vendas, orçamentos, devoluções e estoque fracionado) e a gestão financeira determinística (DRE Gerencial, Fluxo de Caixa, Conciliação, Contas a Pagar/Receber, Indicadores Gerenciais, Orçamento Multi-Filial e Planejamento/Forecast).

A arquitetura separa **licenciamento por plano/módulo** (`ApexFeature`), **permissões granulares por perfil** (`ApexPermission`), **isolamento por empresa e filial** (`empresa_id`, `filial_id`, `UsuarioFilial`) e **trilha de auditoria** (Hibernate Envers + `AuditTrailService`).

---

## 2. Arquitetura Oficial e Diretórios

```text
Apex_Gestor_APP/
├── Apex-Gestordemo/          # Backend oficial (Java 25, Spring Boot 4.0.10, Flyway V2..V30, Envers)
├── Apex_Gestor/              # Frontend oficial multi-superfície (Angular 21.2.27, Ionic 8, Capacitor 8, Electron 42)
├── docs/                     # Documentação técnica, arquitetura, banco, modernização e operação
├── infra/                    # Configurações MySQL PITR, observabilidade e scripts auxiliares
├── scripts/                  # Automação CLI (apex-cli, auditoria de segredos/JPA, backup/restore)
├── tests/                    # Scripts de teste de carga k6
├── compose.yaml              # Topologia base Docker (MySQL 8.4, API, Web, RabbitMQ opcional)
├── compose.{dev,test,prod,observability}.yaml
├── .env.example              # Modelo seguro de variáveis de ambiente (sem segredos)
└── package.json              # Scripts unificados de governança e execução (v4.0.0)
```

---

## 3. Funcionalidades Disponíveis vs. Módulos em Desenvolvimento

### Disponíveis na base 4.0 (`main`)
- **Núcleo & Segurança:** Autenticação JWT com denylist de sessão, cookies `HttpOnly`/`SameSite=Strict`, CSRF, Rate Limiting (Bucket4j), RBAC granular (`75` permissões `ApexPermission`), licenciamento por módulo (`8` features `ApexFeature`), isolamento multi-filial por CNPJ e conformidade LGPD (consentimento e job de retenção/anonimização).
- **Gestão Comercial & Cadastros Unificados:** Clientes, Fornecedores, Produtos (com conversão de 15 unidades de medida e estoque `BigDecimal(15,4)`), Funcionários/Usuários, Categorias, Grupos de Produtos, Condições e Formas de Pagamento.
- **PDV, Caixa & Estoque:** PDV multiabas offline-first (IndexedDB / SQLite WAL no Electron + Outbox idempotente `V28`), atalhos de teclado, impressão A4/80mm/58mm, caixa hierárquico em 3 níveis (`V21`) com SoD estrito (Vendedor != Caixa) e separação entre numerário físico e pagamentos eletrônicos, importação manual de NF-e XML (`V22`, parser XXE-hardened e De-Para), perdas, avarias, transferências atômicas entre filiais e estornos (`ARC-07` / `V30`).
- **Vendas, Orçamentos & Pagamentos:** Descontos bidirecionais (`%` e `R$`) com alçada gerencial, pagamentos divididos (Dinheiro, PIX, TEF, Boleto CNAB, Crediário), cancelamentos, devoluções com crédito em conta, comissões e orçamentos (`/quotes`) com conversão idempotente em venda.
- **Inteligência Financeira (Motor Determinístico):** Plano de Contas, Centros de Custo, DRE Gerencial de 17 linhas (AV%, AH%, comparativo entre filiais e competência vs. caixa), Fluxo de Caixa realizado/previsto/projetado e conciliação bancária, Contas a Pagar/Receber, Despesas, Indicadores Gerenciais + `AdmCalcEngine` (ponto de equilíbrio, liquidez, ROI/ROA/ROE/ROIC, VPL/TIR), Orçamento Empresarial Multi-Filial com SoD (`V18`/`V20`) e Forecast com 7 métodos estatísticos (`V19`/`V29`).
- **Núcleo Fiscal (`V26`) & Multiplataforma:** Estrutura NF-e/NFC-e 4.00, cofre A1 AES-256-GCM, geração de DANFE com QR Code ISO/IEC 18004 (ZXing `3.5.3`) e trava *fail-closed* para produção sem provedor real; builds Web, Desktop Electron (`42.0.1`) e Mobile Ionic/Capacitor Android (`8.6.3`).

### Em desenvolvimento / Pendências externas (NÃO homologadas para produção nacional na `main`)
- **Módulo de Logística Completo (`V31–V36`):** O desenvolvimento integral de agendamentos por janela/capacidade, separação, conferência, cargas/romaneios, custódia logística SSOT, ocorrências, retornos e comprovante POD digital (`com.apexgestor.logistica`, `ADR-010`) está isolado na branch **`wip/logistica-expedicao-v31-v36`** para conclusão e homologação antes de integrar à `main`. Na base 4.0 atual permanece apenas a camada básica de entregas `V27`.
- **Otimização Financeira de Alto Volume (`PERF-F5-01`):** No cenário `k6` com `8.958` vendas/mês, os relatórios gerenciais registraram `p95 = 1.985,42 ms` e heap `2,36 GB` (`0,00%` de erros), mantendo-se no backlog pós-consolidação para migração completa para agregação SQL e cache.
- **Credenciais e Homologações Externas Obrigatórias:** Emissão fiscal em produção exige certificado digital **A1** e **CSC** por UF/SEFAZ; pagamentos eletrônicos exigem credenciais reais de **PSP PIX** e **TEF/Pinpad**; operação física de loja requer validação em impressora térmica ESC/POS, balança serial e leitor de código de barras; distribuição desktop/mobile assinada requer certificados **Authenticode** (`WIN_CSC_LINK`) e **Android Keystore**.

---

## 4. Tecnologias Utilizadas

| Camada | Stack Verificada |
|---|---|
| Backend | Java 25 (Temurin), Spring Boot 4.0.10, Spring Security, Spring Data JPA, Hibernate Envers, Flyway, Bucket4j, OpenPDF, ZXing 3.5.3 |
| Banco de Dados | MySQL 8.4 (`db/migration-mysql/V2..V30`), H2 em modo MySQL para testes rápidos (`db/migration/V2..V30`) |
| Frontend Web | Angular 21.2.27 LTS (`@angular/build` 21.2.32), TypeScript ~5.9.3, Ionic 8.8.21 |
| Desktop & Mobile | Electron 42.0.1 (SQLite WAL + IPC seguro) e Capacitor 8.6.3 (Android SDK 36) |
| Infra & QA | Docker Compose, Caddy TLS, Prometheus/Grafana/OTel, Maven Surefire/Failsafe, JaCoCo, Karma/Jasmine, Playwright, k6, Trivy, CodeQL |

---

## 5. Configuração do Ambiente

### Pré-requisitos
- **Java 25** (JDK Temurin 25+)
- **Node.js 22+** e npm
- **Docker Desktop / Docker Engine com Compose v2** (necessário para MySQL 8.4 em container, Testcontainers e stack completa)

### Passo 1 — Variáveis de Ambiente (`.env`)
Copie o template `.env.example` (nunca versione `.env` real nem credenciais):

```powershell
copy .env.example .env
```

Ajuste no `.env` pelo menos `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `APEX_JWT_SECRET` (mínimo 32 caracteres aleatórios) e `APEX_PRIVACY_HASH_PEPPER`.

### Passo 2 — Instalação das Dependências do Frontend

```bash
cd Apex_Gestor
npm ci
```

---

## 6. Como Inicializar (Local ou Docker Compose)

### Opção A — Stack Completa via Docker Compose (Recomendado)
Sobe MySQL 8.4 (`apex-db` com Flyway `classpath:db/migration-mysql`), API (`backend-api`) e Nginx Web (`web-client`):

```bash
docker compose -f compose.yaml -f compose.dev.yaml up -d --build apex-db backend-api web-client
```

Ou usando o orquestrador CLI da raiz (`apex.ps1` / `apex.sh` / npm):

```bash
npm run infra:doctor
npm run infra:up
```

### Opção B — Inicialização Manual (MySQL + Backend + Frontend)
1. **Inicializar somente o MySQL 8.4 em container (porta `2705` no host por padrão):**
   ```bash
   docker compose -f compose.yaml -f compose.dev.yaml up -d apex-db
   ```
2. **Inicializar o Backend (da raiz do repositório):**
   ```bash
   npm run dev:backend
   ```
   *(Executa `node scripts/run-maven.cjs spring-boot:run` dentro de `Apex-Gestordemo/`).*
3. **Inicializar o Frontend Web Angular (em outro terminal, porta `4200`):**
   ```bash
   npm run dev:frontend
   ```
4. **Inicializar o Cliente Desktop Electron (opcional):**
   ```bash
   npm run dev:desktop
   ```

### Como Acessar a Aplicação
- **Web Staff / ERP (dev server):** `http://localhost:4200` (ou `http://127.0.0.1:4200`)
- **API Backend:** `http://localhost:8080`
- **Healthcheck Actuator:** `http://localhost:8080/actuator/health`
- **MySQL 8.4 (Compose):** `127.0.0.1:2705` (banco `apex_db`, usuário `apex_app`)

> Em ambientes com `APEX_SEED_HOMOLOGACAO=true` (apenas dev/test; desabilitado em `prod`), usuários de demonstração são semeados pelo `HomologacaoDataSeeder`.

---

## 7. Como Executar os Testes e Auditorias

```bash
# Auditoria de segredos e convenções Spring Data JPA
node scripts/audit-no-secrets.cjs
node scripts/audit-spring-data-jpa.cjs

# Testes de infraestrutura Node
node --test scripts/infra/apex-infra.test.mjs

# Backend: suíte rápida H2 + verificação JaCoCo (gates >= 78% LINE / 52% BRANCH)
node scripts/run-maven.cjs -B test
cd Apex-Gestordemo && ./mvnw -B jacoco:report jacoco:check

# Backend: integração MySQL 8.4 real via Testcontainers (requer Docker ativo)
node scripts/run-maven.cjs -B -Pmysql-integration verify

# Frontend: lint, testes Karma com cobertura (82/69/78/84) e build
npm --prefix Apex_Gestor run lint
npm --prefix Apex_Gestor run test:coverage
npm --prefix Apex_Gestor run test:electron
npm --prefix Apex_Gestor run build:web

# Segurança de dependências de produção (0 CVEs aceitos)
npm --prefix Apex_Gestor audit --omit=dev --audit-level=high

# E2E Playwright (contra aplicação rodando)
npm --prefix Apex_Gestor run e2e
```

---

## 8. Documentação, Decisões Arquiteturais e Contribuição

- **Decisões Arquiteturais (ADRs):** [.agents/memory/architecture-decisions.md](.agents/memory/architecture-decisions.md) e [.agents/decisions/](.agents/decisions/)
- **Relatórios da Modernização e Fase 4.1:** [docs/modernizacao/FASE_4_1/](docs/modernizacao/FASE_4_1/)
- **Banco de Dados e DER:** [docs/database/](docs/database/) e `Apex-Gestordemo/src/main/resources/db/migration-mysql/`
- **Segurança:** [SECURITY.md](SECURITY.md)
- **Guia de Contribuição:** [CONTRIBUTING.md](CONTRIBUTING.md)
