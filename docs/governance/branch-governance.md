# Governança de Branches — Apex Gestor

- **Repositório:** `Yuri-TaiyouShield/Apex_Gestor_APP`
- **Branch principal:** `main` (SHA `00036415325f3777378d56d239959dbaf53cfade`)
- **Data da auditoria e migração:** 2026-11-22
- **Estado de homologação:** `CONCLUÍDO E HOMOLOGADO`

## 1. Objetivo

Estabelecer e manter a governança de branches do monorepo Apex Gestor (Java 21/Spring Boot 3 + MySQL/Flyway + Angular/TypeScript + Ionic/Capacitor + Electron + Docker/GitHub Actions), garantindo que:

1. Qualquer desenvolvedor identifique imediatamente, pelo nome da branch no GitHub, o **tipo de alteração**, a **plataforma** (`web`, `desktop`, `mobile`, `api`), a **camada arquitetural** (`frontend`, `backend`, `fullstack`, `database`, `infra`), o **módulo funcional** e a **funcionalidade específica**.
2. Nenhuma operação de governança reescreva histórico, altere SHAs de commits existentes, execute force push ou remova proteções da `main`.
3. Todas as Pull Requests ativas mantenham rastreabilidade explícita do SHA original e da solicitação substituída.

## 2. Classificação das Linhas do Repositório

| Categoria | Quantidade (Remotas / Locais) | Política |
|---|---|---|
| Branch principal (`main`) | 1 / 1 | Protegida por ruleset (`deletion`, `non_fast_forward`, `copilot_code_review`, `required_signatures`, `required_linear_history`). Intocável em migrações de nomes. |
| Branches de desenvolvimento renomeadas e padronizadas | 21 / 20 | Renomeadas via endpoint oficial do GitHub (`POST /repos/{owner}/{repo}/branches/{branch}/rename`) com 100% de preservação de SHA e sincronização de upstream local. |
| Branches de desenvolvimento já aderentes ao padrão semântico | 4 / 4 | Mantidas (`ci/infra-actions-sha-pinning-node24`, `ci/infra-deploy-publico-demonstracao`, `ci/infra-runners-node24-upgrade`, `feat/backend-saas-feature-flags-planos`). |
| Branches de release (`release/v*`) | 7 / 7 | Marcos versionados estabilizados (`v3.0.0` a `v5.0.0`). Mantidas para comparação e demonstração de edições. |
| Branches arquivadas (`archive/*`) | 5 / 5 | Snapshots históricos legados (`v1.0`, `v2.0`, `v3.0` e experimentos de hardening/healthchecks). Mantidas apenas para consulta histórica. |
| Branches automatizadas / publicação | 2 / 0 | `gh-pages` (publicação GitHub Pages) e `dependabot/npm_and_yarn/Apex_Gestor/npm_and_yarn-47c4268404` (PR #26 ativa). Preservadas sem renomeação. |
| **Total** | **40 remotas / 37 locais** | **42 referências lógicas auditadas (35 pares local+remota, 2 somente locais em desenvolvimento, 5 somente remotas).** |

## 3. Regras de Segurança e Condições de Parada

- **Proibido:** `git push --force`, `git rebase` em branches publicadas, merges automáticos não solicitados, exclusão de branches independentes ou remoção de rulesets.
- **Mecanismo de renomeação:** uso exclusivo da API de rename do GitHub seguida de `git fetch origin --prune`, `git branch -m` local e `git branch --set-upstream-to`.
- **Verificação pós-operação:** comparação bit a bit do SHA (`git rev-parse`) antes e depois da renomeação.
- **Gestão de conflitos em PRs:** quando uma branch histórica apresentar conflitos com `main` (caso da PR #31, substituta da #28), a PR é aberta preservando o SHA original (`532e9e44f147e68628ba4b3212bed773612dcebb`) e os 54 arquivos conflitantes ficam documentados em [pull-request-recovery.md](file:///f:/Apex_Gestor_APP/docs/governance/pull-request-recovery.md) para resolução controlada.

## 4. Documentos Relacionados

- [naming-convention.md](file:///f:/Apex_Gestor_APP/docs/governance/naming-convention.md) — Padrão oficial `<tipo>/<plataforma>-<camada>-<modulo>-<funcionalidade>`.
- [branch-inventory.md](file:///f:/Apex_Gestor_APP/docs/governance/branch-inventory.md) — Inventário completo das 42 branches (40 remotas e 37 locais) com SHAs, diffs e módulos.
- [branch-renaming-history.md](file:///f:/Apex_Gestor_APP/docs/governance/branch-renaming-history.md) — Matriz de migração antes/depois, justificativas por commit e comprovação de SHA.
- [pull-request-recovery.md](file:///f:/Apex_Gestor_APP/docs/governance/pull-request-recovery.md) — Recuperação das PRs #19 -> #30, #28 -> #31 e #29 -> #32.
- [validation-report.md](file:///f:/Apex_Gestor_APP/docs/governance/validation-report.md) — Evidências técnicas e avaliação dos critérios `BR-01..BR-10` e `PR-01..PR-15`.
