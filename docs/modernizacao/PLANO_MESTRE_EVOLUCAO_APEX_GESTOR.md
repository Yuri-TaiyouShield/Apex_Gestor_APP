# Plano Mestre de Evolucao — Apex Gestor

## 1. Estrategia Executada em Ondas (Wave 0 a Wave 3)

| Onda | Objetivo | Entregas Integradas | Commits / Merges |
|---|---|---|---|
| **Wave 0 — Preservacao & Baseline** | Isolar working tree sem perda de codigo ou exposicao de segredos | Branch `feat/modernizacao-integral-apex-gestor`, baseline `145` testes Maven / `314` specs Karma | `e51ddd56` |
| **Wave 1 — Diagnostico & Blueprint** | Revalidacao read-only e mapa disjunto de ownership por arquivo | Relatorios de arquitetura, DB/fiscal, seguranca, PDV/frontend, DevOps/QA | Board `#11..#18` |
| **Wave 2A — Fundacao Compartilhada** | Actuator nativo, OpenAPI 3, Caffeine/Redis, Bucket4j, OpenPDF, JaCoCo | `pom.xml`, `com.apexgestor.shared.*`, `ActuatorHealthProbesTests` | `69906895` |
| **Wave 2B — Execucao Paralela Disjunta** | Desktop/Android, DevOps/SRE, Frontend Core, Seguranca, DB/Estoque, Fiscal, Pagamentos/Comercial, PDV Offline/HW | 8 frentes sem colisao de escrita | `3c6e4120`, `0b503b89`, `c9c8d71c`, `bbe83178`, `962d7d2c`, `8200fe85`, `727c1a18`, `f39ca3fc` |
| **Wave 2C — Arquitetura & QA Suite** | Decomposicao dos 7 God Services, projecoes SQL, `/api/v1`, `/paginado`, concorrencia, MySQL `8.4.9` IT, E2E, k6 | Refatoracao financeira preservando equivalencia matematica + suites QA | `6095caec`, `f3076569` |
| **Wave 3 — Integracao Final & Documentacao** | Alinhamentos pos-merge (`BigDecimal` estoque, `test:electron`), suite completa, 10 docs + `.docx` + memoria | `7f19086b`, `c09a2471`, `6860df26` + commit documental | `8f3bd7a6` -> `HEAD` |

## 2. Proximos Passos Pos-Modernizacao (Backlog Controlado)

1. Ajustar ou ampliar specs unitarias dos novos modulos `core/offline` e `core/hardware` para superar os thresholds `{82, 69, 78, 84}` em `Apex_Gestor/src/karma.conf.js`.
2. Executar a suite Playwright (`compose.test.yaml --profile e2e`), `verify-backup-restore.{ps1,sh}` e scripts `tests/load/k6/*.js` em ambiente com Docker Engine e `k6` ativos.
3. Configurar variaveis secretas de producao (`APEX_JWT_SECRET`, `APEX_PRIVACY_HASH_PEPPER`, `APEX_FISCAL_MASTER_KEY`, `APEX_BACKUP_ENCRYPTION_KEY`, certificados A1 e PSPs) antes do primeiro deploy produtivo.
