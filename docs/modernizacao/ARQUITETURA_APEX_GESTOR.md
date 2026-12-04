# Arquitetura Consolidada — Apex Gestor

## 1. Visao Geral do Monorepo

- **Backend (`Apex-Gestordemo`):** Java `25.0.4.1` (Temurin LTS), Spring Boot `4.0.0`, Maven `3.9.9`, MySQL `8.4.9` + Flyway (`V2..V28` com paridade H2 `db/migration/` e MySQL `db/migration-mysql/`), Hibernate Envers, Spring Security + Bucket4j `8.23.0`, Springdoc OpenAPI, Caffeine/Redis cache, OpenPDF `3.0.7`, Micrometer/OTel + Logstash JSON.
- **Frontend (`Apex_Gestor`):** Angular `19.2.22`, Ionic `8.8.6`, Capacitor `8.3.4` (Android), Electron `42.0.1` (Desktop PDV com `node:sqlite` WAL e ponte de hardware), Playwright `1.61.0`, Karma/Jasmine.
- **Infraestrutura:** Docker Compose (`compose.yaml`, `compose.dev.yaml`, `compose.test.yaml`, `compose.prod.yaml`, `compose.observability.yaml`), Caddy `2.9` TLS, Nginx rate-limited proxy, MySQL PITR (`my-pitr.cnf`), Prometheus/Grafana/OTel Collector, GitHub Actions (`main.yml`, `backend-ci.yml`, `security-sast.yml`, `deploy-release.yml`).

## 2. Decomposicao dos God Services (`com.apexgestor.financeiro.*`)

Todos os 7 God Services mantiveram suas fachadas e contratos publicos preservando equivalencia exata de calculo (validada em `AnalyticalSqlEquivalenceTests`):

| Service | Antes (linhas) | Depois (linhas) | Colaboradores Extraidos |
|---|---|---|---|
| `IndicadoresAdministrativosService` | `3.664` | `223` | `BalancoParametroService`, `CapitalGiroLiquidezCalculator`, `RentabilidadePontoEquilibrioCalculator`, `PrecificacaoSimulacaoService`, `InvestimentoDiagnosticoEngine`, `IndicadoresMathSupport` |
| `FluxoCaixaService` | `3.070` | `206` | `ContaFinanceiraManager`, `MovimentacaoLiquidacaoService`, `ConciliacaoBancariaService`, `FluxoCaixaPainelProjecaoEngine`, `FluxoCaixaSupport` |
| `ForecastCalculoEngine` | `2.613` | `521` | `ForecastSeriesProjector`, `ForecastDreMatrixAssembler`, `ForecastFluxoNcgProjector`, `ForecastComparativoAcuraciaEngine`, `ForecastEngineMath` |
| `DreGerencialService` | `2.296` | `229` | `DreEstruturaModelo`, `DreApuracaoCollector`, `DreEstruturaAggregator`, `DreAnaliseDiagnosticoEngine`, `DreExportacaoService` |
| `ForecastEstrategicoService` | `2.100` | `287` | `ForecastLifecycleService`, `ForecastConsultaExportService`, `ForecastSupport` |
| `OrcamentoEmpresarialService` | `1.819` | `232` | `OrcamentoLifecycleWorkflowService`, `OrcamentoBaseHistoricaGenerator`, `OrcamentoConsultaExportService`, `OrcamentoSupport` |
| `OrcamentoCalculoService` | `1.457` | `278` | `OrcamentoRealizadoComprometidoExtractor`, `OrcamentoArvoreComparativaCalculator`, `OrcamentoDimensaoAggregator` |

## 3. Padroes Estruturais Aplicados

- **Versionamento & Paginacao:** 34 controllers expostos em `/api/...` e `/api/v1/...`, com 11 endpoints `/paginado` usando `PageResponse<T>` e `PaginationUtils` (limite maximo `100` registros/pagina).
- **Consultas Analiticas SQL:** `DreAnaliticoRepository`, `FluxoCaixaAnaliticoRepository`, `IndicadoresAnaliticoRepository` + 11 `*QueryRepository` auditados por `scripts/audit-spring-data-jpa.cjs` (somente JPQL `SELECT` read-only com `:empresaId` e projecoes DTO).
- **Higiene JPA/Spring:** `@Data` removido de 66 entidades JPA (substituido por `@Getter`, `@Setter`, `@ToString(onlyExplicitlyIncluded=true)` e `equals`/`hashCode` seguro para `HibernateProxy`); injecao por construtor nos controllers e services; `EntityNotFoundException` mapeado para RFC 7807 `404` em `ApiExceptionHandler`.
- **Frontend Modular:** `core/models/*`, `core/api/*`, `core/lazy-icons.ts`, subcomponentes em `pages/finance/{foundation,cash-flow,indicators}/`, bundle inicial reduzido de `1.29 MB` para `1.25 MB` (**0 budget warnings**).
