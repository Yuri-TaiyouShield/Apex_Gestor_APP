# MAPA ARQUITETURAL DO PROJETO — APEX GESTOR (UNDERSTAND ANYTHING)

**Repositório:** `F:\Apex_Gestor_APP`  
**Commit Base:** `2c66f7218d27dc87843328081c6b52701fb5e31d`  
**Arquivos de Código/Manifesto Mapeados (respeitando `.gitignore`):** 749 arquivos | **Nós no Grafo (`.ua/knowledge-graph.json`):** 1.799 | **Arestas:** 6.567  
**Motor de Atualização:** Incremental (`F:\ai-agent-engineering\scripts\understand-project.mjs`)

---

## 1. Organização dos Diretórios

```text
F:\Apex_Gestor_APP\
├── Apex-Gestordemo/                # Backend corporativo Java 25 / Spring Boot 4.0.0
│   ├── src/main/java/
│   │   ├── Controller/             # Controllers REST principais (Vendas, Estoque, Financeiro, Forecast, Orçamento)
│   │   ├── Service/                # Serviços transacionais (AuthorizationService, TenantScopeService, ForecastEstrategicoService...)
│   │   ├── Repository/             # Interfaces Spring Data JPA
│   │   ├── Model/                  # Entidades JPA, Enums e modelos auditados com Hibernate Envers
│   │   ├── DTO/                    # Contratos de entrada/saída e validações Jakarta
│   │   └── com/Apex/Apex_Gestordemo/
│   │       ├── ApexGestordemoApplication.java
│   │       ├── security/           # JWT, RBAC (ApexPermission), Licensing (ApexFeature), SoD
│   │       └── web/                # Filtros HTTP (RequestTraceFilter) e ProblemDetail
│   └── src/main/resources/
│       ├── db/migration/           # Migrações Flyway V2 a V19 (H2 / Padrão)
│       └── db/migration-mysql/     # Migrações Flyway V2 a V19 específicas MySQL 8.4
├── Apex_Gestor/                    # Aplicação Cliente Multi-Plataforma (Angular 19 / Ionic 8)
│   ├── src/app/
│   │   ├── core/                   # models.ts, auth.service.ts, apex-api.service.ts, session.service.ts, guards
│   │   └── pages/ & components/    # Módulos operacionais, PDV, Financeiro e Design System 2.0
│   ├── electron/                   # Shell Desktop PDV (Electron 42.0.1)
│   ├── android/                    # Shell Mobile Android (Capacitor 8.3.4)
│   └── e2e/                        # Suíte de testes End-to-End (Playwright)
├── apps/ & packages/               # Governança de workspaces do monorepo v4.0.0
├── docs/                           # Documentação arquitetural, DER, RBAC e homologação
├── scripts/ & tools/audit/         # Scripts de auditoria JPA, build e validação
└── .agents/                        # Mapa arquitetural, decisões Search-First e Memória Persistente
```

---

## 2. Pontos de Entrada (Entrypoints)

1. **Backend API:** `Apex-Gestordemo/src/main/java/com/Apex/Apex_Gestordemo/ApexGestordemoApplication.java` (porta padrão `8080`, healthcheck em `/actuator/health`).
2. **Frontend Web / SPA:** `Apex_Gestor/src/main.ts`, `Apex_Gestor/src/app/app.config.ts` e `Apex_Gestor/src/app/app.routes.ts` (porta dev `4200`).
3. **Desktop PDV (Electron):** `Apex_Gestor/electron/main.cjs` (empacotamento via `electron-builder` com manifesto de segurança e ofuscação).
4. **Mobile (Capacitor / Ionic):** `Apex_Gestor/capacitor.config.ts` (perfis `mobile-staff` e `mobile-client`).

---

## 3. Módulos Principais de Domínio

- **Cadastros Unificados:** Produtos, Categorias, Fornecedores, Clientes, Endereços e Usuários.
- **Vendas & PDV (Fluxo Vendedor -> Caixa):** Orçamentos, Pedidos de Venda, Itens de Venda, Pagamentos, Devoluções e Baixa de Estoque.
- **Estoque & Nota Fiscal de Entrada:** Controle de saldo, cálculo de custo médio ponderado, inventário e entrada de NF.
- **Financeiro, Orçamento Empresarial & Motor de Forecast (AdmCalc):** Plano de contas, centros de custo, fluxo de caixa, tesouraria, conciliação, balanço patrimonial, orçamento empresarial (`V18`) e planejamento/forecast estratégico (`V19`).
- **Segurança, RBAC, Multi-Tenant & LGPD:** Controle granular por `ApexPermission`, licenciamento de módulos por `ApexFeature`, `AuthorizationService`, `TenantScopeService`, segregação de funções (SoD) e trilha de auditoria Envers.

---

## 4. Dependências Internas e Hubs Centrais (Verificados no Grafo)

- **No Frontend Angular (`Apex_Gestor/src/app/core/`):**
  - `models.ts` (96 consumidores diretos)
  - `auth.service.ts` (69 consumidores diretos)
  - `apex-api.service.ts` (65 consumidores diretos)
  - `session.service.ts` (54 consumidores diretos)
  - `ui/dialog.service.ts` (50 consumidores) e `ui/toast.service.ts` (45 consumidores)
- **No Backend Java (`Apex-Gestordemo/src/main/java/`):**
  - `com/Apex/Apex_Gestordemo/security/ApexPermission.java` (41 consumidores diretos)
  - `Model/StatusConfiabilidadeIndicador.java` (37 consumidores diretos)
  - `Service/AuthorizationService.java` (36 consumidores diretos)
  - `Model/GrupoDreGerencial.java` (36 consumidores diretos)
  - `Service/TenantScopeService.java` (34 consumidores diretos)
  - `Model/Usuario.java` (32), `Model/Cliente.java` (30) e `Model/Venda.java` (30 consumidores)

---

## 5. Dependências Externas Críticas

| Camada | Tecnologia / Biblioteca | Versão Verificada |
|---|---|---|
| **Backend Runtime & Framework** | Java / Spring Boot | Java 25 (`pom.xml`) / Spring Boot `4.0.0` |
| **Persistência & Auditoria** | Hibernate ORM + Envers / Flyway / MySQL | MySQL `8.4` / `flyway-mysql` (`V2` a `V19`) |
| **Mensageria & Documentos** | Spring AMQP / Spring AI PDF Reader | Spring AI `1.0.2` |
| **Testes Backend** | JUnit Jupiter / Spring Security Test / Testcontainers | Testcontainers `2.0.2` |
| **Frontend & Mobile** | Angular / Ionic / Capacitor / RxJS | Angular `19.2.22` / Ionic `8.8.6` / Capacitor `8.3.4` |
| **Desktop & E2E** | Electron / Playwright | Electron `42.0.1` / Playwright `^1.61.0` |

---

## 6. Funções e Classes Críticas (Alto Blast Radius)

1. `Apex_Gestor/src/app/core/models.ts` (`in-degree: 96`), `auth.service.ts` (`69`) e `apex-api.service.ts` (`65`): Contratos TypeScript e clientes HTTP centrais do frontend.
2. `ApexPermission.java` (`in-degree: 41`) e `Service/AuthorizationService.java` (`in-degree: 36`): Núcleo de autorização RBAC do backend.
3. `Service/TenantScopeService.java` (`in-degree: 34`): Isolamento multi-tenant (`empresaId` / `filialId`) em todas as operações de negócio.
4. `Model/Usuario.java` (`32`), `Model/Cliente.java` (`30`) e `Model/Venda.java` (`30`): Entidades centrais do domínio ERP/PDV.

---

## 7. Relações entre Componentes e 8. Fluxos de Dados

```text
[Cliente Angular/Ionic/Electron (apex-api.service.ts / auth.service.ts)]
   │  (HTTP REST + Bearer JWT + Tenant Scope)
   ▼
[RequestTraceFilter] ──> [AuthorizationService + TenantScopeService + ApexPermission / ApexFeature]
   │
   ▼
[Controller/* (REST Controllers)] ──(Validação Jakarta + DTO/*)──> [Service/* (@Transactional)]
   │                                                                  │
   │                                                                  ├──> [Auditoria Envers / LGPD / SoD]
   ▼                                                                  ▼
[Repository/* (Spring Data JPA)] ───────────────────────────> [MySQL 8.4 (Porta 2705, Flyway V2-V19)]
```

---

## 9. Contratos de APIs e 10. Pontos de Integração

- **API REST Principal:** `http://localhost:8080/api/...` protegida por `APEX_SECURITY_REQUIRE_AUTH=true` e `APEX_JWT_SECRET`.
- **Observabilidade & Health:** `http://localhost:8080/actuator/health`.
- **Banco de Dados Relacional:** MySQL 8.4 em container Docker (`apex-gestor-db`, porta host `2705 -> 3306`), gerenciado pelas migrações Flyway `V2__erp_operacional_core.sql` até `V19__planejamento_forecast.sql` (`classpath:db/migration-mysql`).
- **Qualidade & Auditoria Automatizada:** `npm run quality` (`scripts/audit-spring-data-jpa.cjs`, testes Maven, ESLint Angular e Karma ChromeHeadless).
