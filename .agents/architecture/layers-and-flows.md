# CAMADAS ARQUITETURAIS E FLUXOS DE EXECUÇÃO — APEX GESTOR

## 1. Distribuição de Nós por Camada (`.ua/knowledge-graph.json`)

1. **Camada de Apresentação & REST API (`api`):** Controllers Spring Web em `Controller/*` e `com/Apex/Apex_Gestordemo/web/*`, contratos HTTP e mapeamento de erros (`ProblemDetail`).
2. **Camada de Segurança, RBAC & LGPD (`security`):** Autenticação JWT (`APEX_JWT_SECRET`), `ApexPermission`, `ApexFeature`, `AuthorizationService`, `TenantScopeService`, segregação de funções (SoD) e proteção de dados pessoais.
3. **Camada de Domínio & Regras de Negócio (`service`):** Serviços transacionais em `Service/*` cobrindo Vendas, Estoque, Custo Médio, Nota Fiscal de Entrada, Despesas, Tesouraria, Balanço Patrimonial, Orçamento Empresarial e Planejamento/Forecast (`ForecastEstrategicoService`).
4. **Camada de Persistência & Migrações (`data`):** Entidades JPA em `Model/*`, contratos em `DTO/*`, auditoria Hibernate Envers, repositórios Spring Data JPA em `Repository/*` (auditados por `scripts/audit-spring-data-jpa.cjs`) e migrações Flyway (`V2` a `V19` em `db/migration` e `db/migration-mysql`).
5. **Camada Cliente Multi-Plataforma (`ui`):** Angular 19.2.22, Ionic 8.8.6, Capacitor 8.3.4 (Android Staff/Client) e Electron 42.0.1 (PDV Desktop), centrada nos serviços nucleares `Apex_Gestor/src/app/core/` (`models.ts`, `auth.service.ts`, `apex-api.service.ts`, `session.service.ts`).
6. **Camada de Infraestrutura & Qualidade (`utility`):** Scripts de automação, validação de arquivos, manifesto de segurança e Docker Compose.

## 2. Regras de Dependência entre Camadas

- `api` (`Controller/*`) -> `service` (`Service/*`) -> `data` (`Repository/*`, `Model/*`, `DTO/*`).
- `security` (`ApexPermission`, `ApexFeature`, `AuthorizationService`, `TenantScopeService`) atua transversalmente sobre `api` e `service`.
- `ui` (`Apex_Gestor/src/app/*`) comunica-se exclusivamente via contratos HTTP/REST documentados com `api`.
