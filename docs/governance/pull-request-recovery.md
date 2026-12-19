# Recuperação das Pull Requests #19, #28 e #29 — Apex Gestor

## 1. Resumo das Pull Requests Recuperadas

| PR Anterior | Nova PR | URL da Nova PR | Branch Original | Branch Reorganizada (Atual) | Base | SHA Original / Atual | Commits / Arquivos / Diff | Estado / Mergeability |
|---|---|---|---|---|---|---|---|---|
| **#19** | **#30** | https://github.com/Yuri-TaiyouShield/Apex_Gestor_APP/pull/30 | `codex/bootstrap-ui-design-system` | `feat/web-frontend-design-system-prototipo-bootstrap` | `main` | `299de47fe07975cd21d526a608550d48b7b9831d` | 4 commits (4 à frente, 4 atrás da `main`) · 24 arquivos (`+2078` / `-302`) | `OPEN` · `MERGEABLE` (0 conflitos) |
| **#28** | **#31** | https://github.com/Yuri-TaiyouShield/Apex_Gestor_APP/pull/31 | `consolida-v1-operacional` | `feat/fullstack-operacional-caixa-estoque-auditoria-privacidade` | `main` | `532e9e44f147e68628ba4b3212bed773612dcebb` | 3 commits (3 à frente, 21 atrás da `main`) · 232 arquivos (`+38668` / `-281`) | `OPEN` · `CONFLICTING` (54 arquivos conflitantes documentados) |
| **#29** | **#32** | https://github.com/Yuri-TaiyouShield/Apex_Gestor_APP/pull/32 | `codex/consolida-v1-operacional-homologada` | `feat/fullstack-financeiro-dre-fluxo-caixa-indicadores` | `main` | `65be7f1272e4263126144c00267f77b2e1b2064d` | 21 commits (21 à frente, 0 atrás da `main`) · 599 arquivos (`+73046` / `-3165`) | `OPEN` · `MERGEABLE` (0 conflitos) |

## 2. Preservação de Conteúdo e Rastreabilidade

Em todas as três solicitações (#30, #31 e #32):

- O **título original** foi reproduzido caractere por caractere:
  - PR #30 (ex-#19): `feat: Gestor Apex Bootstrap UX prototype`
  - PR #31 (ex-#28): `Consolida v1 operacional`
  - PR #32 (ex-#29): `integra ambiente completo e organiza v1 operacional`
- A **descrição técnica original** foi recuperada via `gh pr view <num> --json body` e mantida sem cortes ou edições.
- Ao final da descrição, foi anexada a seção padronizada `## Histórico da solicitação`, referenciando a PR anterior, o nome da branch original, o nome da branch reorganizada e o SHA completo de referência.

## 3. Análise de Conflitos e Plano de Resolução (PR #31 / ex-#28)

Conforme a regra de parada por conflitos (Seção 13.4), **nenhum merge, rebase ou force push foi executado** na branch `feat/fullstack-operacional-caixa-estoque-auditoria-privacidade` (`532e9e44f147e68628ba4b3212bed773612dcebb`).

### 3.1. Diagnóstico

- A branch da PR #31 está **21 commits atrás e 3 commits à frente** de `origin/main` (`00036415325f3777378d56d239959dbaf53cfade`).
- O commit `532e9e44` corresponde à primeira consolidação da v1 operacional (em árvore pré-v3/v4), cuja evolução completa e atualizada já foi posteriormente reintegrada sobre o topo da `main` na linha `fe7055fb -> c68baa5f -> 47adeafb -> ... -> 65be7f12` (atual PR **#32**, que possui **0 commits atrás da `main` e 0 conflitos**).

### 3.2. Lista dos 54 Arquivos Conflitantes em `git merge-tree origin/main 532e9e44`

1. `.gitignore`
2. `Apex-Gestordemo/Dockerfile`
3. `Apex-Gestordemo/pom.xml`
4. `Apex-Gestordemo/src/main/java/Controller/AuthController.java`
5. `Apex-Gestordemo/src/main/java/Controller/FornecedorController.java`
6. `Apex-Gestordemo/src/main/java/Controller/UsuarioController.java`
7. `Apex-Gestordemo/src/main/java/Model/AuditLog.java`
8. `Apex-Gestordemo/src/main/java/Model/Cliente.java`
9. `Apex-Gestordemo/src/main/java/Repository/AuditLogRepository.java`
10. `Apex-Gestordemo/src/main/java/Repository/DespesaRepository.java`
11. `Apex-Gestordemo/src/main/java/Repository/ProdutoRepository.java`
12. `Apex-Gestordemo/src/main/java/Repository/VendaRepository.java`
13. `Apex-Gestordemo/src/main/java/Service/ClienteService.java`
14. `Apex-Gestordemo/src/main/java/Service/FinanceiroService.java`
15. `Apex-Gestordemo/src/main/java/Service/JwtTokenService.java`
16. `Apex-Gestordemo/src/main/java/Service/ProdutoService.java`
17. `Apex-Gestordemo/src/main/java/Service/VendaService.java`
18. `Apex-Gestordemo/src/main/java/com/Apex/Apex_Gestordemo/ApexGestordemoApplication.java`
19. `Apex-Gestordemo/src/main/java/com/Apex/Apex_Gestordemo/SecurityConfig.java`
20. `Apex-Gestordemo/src/main/resources/application.properties`
21. `Apex-Gestordemo/src/test/java/com/Apex/Apex_Gestordemo/ApexGestordemoApplicationTests.java`
22. `Apex_Gestor/electron/main.cjs`
23. `Apex_Gestor/electron/preload.cjs`
24. `Apex_Gestor/package-lock.json`
25. `Apex_Gestor/package.json`
26. `Apex_Gestor/scripts/wait-api.cjs`
27. `Apex_Gestor/src/app/app.component.css`
28. `Apex_Gestor/src/app/app.component.html`
29. `Apex_Gestor/src/app/app.component.spec.ts`
30. `Apex_Gestor/src/app/app.component.ts`
31. `Apex_Gestor/src/app/app.config.ts`
32. `Apex_Gestor/src/app/app.routes.ts`
33. `Apex_Gestor/src/app/core/apex-api.service.ts`
34. `Apex_Gestor/src/app/core/api-config.service.ts`
35. `Apex_Gestor/src/app/core/api-readiness.service.ts`
36. `Apex_Gestor/src/app/core/auth.interceptor.ts`
37. `Apex_Gestor/src/app/core/auth.service.ts`
38. `Apex_Gestor/src/app/core/entity-config.ts`
39. `Apex_Gestor/src/app/core/license-context.service.ts`
40. `Apex_Gestor/src/app/core/license.service.ts`
41. `Apex_Gestor/src/app/core/models.ts`
42. `Apex_Gestor/src/app/core/privacy.service.ts`
43. `Apex_Gestor/src/app/core/session.service.ts`
44. `Apex_Gestor/src/app/pages/checkout.page.ts`
45. `Apex_Gestor/src/app/pages/dashboard.page.ts`
46. `Apex_Gestor/src/app/pages/entity-list.page.ts`
47. `Apex_Gestor/src/app/pages/login.page.ts`
48. `Apex_Gestor/src/app/pages/point-of-sale.page.ts`
49. `Apex_Gestor/src/app/pages/settings.page.ts`
50. `Apex_Gestor/src/app/pages/storefront.page.ts`
51. `Apex_Gestor/src/main.ts`
52. `Apex_Gestor/src/styles.css`
53. `README.md`
54. `docker-compose.yml`

### 3.3. Plano Recomendado de Resolução

1. **Opção A (Recomendada — Supersessão pela PR #32):** Como todo o escopo funcional de `532e9e44` (caixa, estoque, auditoria, privacidade e scripts multiplataforma) já está integralmente contido e evoluído no commit `fe7055fb` da PR **#32** (`feat/fullstack-financeiro-dre-fluxo-caixa-indicadores`), priorizar a revisão e aprovação da PR **#32** (que está `MERGEABLE` e com todos os 16 checks de CI e qualidade aprovados) e, após sua integração na `main`, encerrar a PR #31 como superada pela #32.
2. **Opção B (Integração isolada da #31):** Caso se deseje integrar apenas a etapa inicial antes dos lotes financeiros V6-V17, utilizar a branch `feat/fullstack-financeiro-contas-pagar-receber-devolucoes` (`47adeafb`, que já parte de `00036415` sem conflitos com a `main`) ou realizar merge de `origin/main` em uma branch derivada com resolução manual dos 54 arquivos.
