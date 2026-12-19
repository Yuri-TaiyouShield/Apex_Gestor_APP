# GRAFO DE DEPENDÊNCIAS INTERNAS E EXTERNAS — APEX GESTOR

## 1. Workspaces e Módulos do Monorepo (`package.json` v4.0.0)

- **Raiz (`apex-gestor-monorepo`):** Orquestração de Husky, `lint-staged` e scripts unificados (`npm run quality`).
- **Backend (`Apex-Gestordemo/`):** Maven / Spring Boot 4.0.0 / Java 25.
- **Cliente Unificado (`Apex_Gestor/`):** Angular 19.2.22 + Ionic 8.8.6 + Capacitor 8.3.4 + Electron 42.0.1.
- **Superfícies Modulares (`apps/*`, `packages/*`):** `backend-api`, `desktop-pdv`, `mobile-cliente`, `mobile-gestao`, `web-cliente` e `packages/shared`.

## 2. Regras de Governança de Dependências

1. **Search First Obrigatório:** Nenhuma dependência nova é adicionada ao `pom.xml` ou `package.json` sem registro prévio em `.agents/decisions/`.
2. **Pinning e Overrides de Segurança:** Pacotes críticos possuem overrides explícitos (`pacote: 20.0.1`, `serialize-javascript: 7.0.5`, `tar: 7.5.15`) para mitigação de CVEs.
3. **Auditoria Spring Data JPA:** O script `node scripts/audit-spring-data-jpa.cjs` valida consultas e mapeamentos antes de qualquer commit (`lint-staged`).
