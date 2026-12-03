# Convenção Oficial de Nomenclatura Semântica de Branches — Apex Gestor

## 1. Formato Obrigatório

```text
<tipo>/<plataforma>-<camada>-<modulo>-<funcionalidade>
```

Quando a alteração atingir apenas uma camada compartilhada (como `backend`, `database` ou `infra`) sem superfície de aplicação específica, o segmento `<plataforma>` é omitido para evitar atribuição artificial de interface:

```text
<tipo>/<camada>-<modulo>-<funcionalidade>
```

Regras léxicas:

- Letras minúsculas e `kebab-case`.
- De 4 a 8 segmentos após o prefixo `<tipo>/`.
- Vocabulário aderente aos módulos reais do código (`Apex-Gestordemo` no backend Spring Boot e `Apex_Gestor` / `apps/*` no frontend).
- Proibidos nomes vagos (`codex/task-*`, `consolidacao-final`, `melhorias`, `ajustes`, `update-v2`).

## 2. Prefixos de Tipo (`<tipo>/`)

| Prefixo | Finalidade |
|---|---|
| `feat/` | Nova funcionalidade de domínio, aplicação ou infraestrutura operacional |
| `fix/` | Correção de defeito funcional, falha de pipeline ou vulnerabilidade |
| `refactor/` | Reestruturação interna sem alteração de comportamento externo |
| `test/` | Suítes e ambientes de testes automatizados (JUnit, Karma/Jasmine, Playwright) |
| `docs/` | Documentação técnica, DER, manuais e governança |
| `chore/` | Organização estrutural do monorepo e tarefas auxiliares |
| `perf/` | Otimização de consultas, índices MySQL, bundle ou tempo de resposta |
| `build/` | Dependências (`pom.xml`, `package.json`), empacotamento e auditoria npm/Maven |
| `ci/` | Pipelines GitHub Actions, runners, deploy automatizado e empacotamento de release |
| `hotfix/` | Correção emergencial de produção |
| `release/` | Linha estabilizada de versão (`release/vX.Y.Z-<edicao-ou-marco>`) |
| `archive/` | Snapshot histórico legado preservado exclusivamente para consulta |

## 3. Identificadores de Plataforma e Camada

| Segmento | Valores Permitidos | Critério de Uso |
|---|---|---|
| **Plataforma** | `web`, `desktop`, `mobile`, `web-mobile`, `web-desktop-mobile`, `api` | Declarar apenas as superfícies cujos arquivos ou contratos foram efetivamente alterados (`Apex_Gestor/src`, `Apex_Gestor/electron`, `Apex_Gestor/android`, `apps/angular-web`, `apps/electron-desktop`, `apps/ionic-mobile`, `apps/gestor-apex-bootstrap`). |
| **Camada** | `frontend`, `backend`, `fullstack`, `database`, `infra`, `ci` | `frontend` para UI/apresentação; `backend` para `Apex-Gestordemo`; `fullstack` quando o diff coordena `Apex-Gestordemo` e `Apex_Gestor`/`apps/*`; `database` para `Apex_BD.sql` e migrations Flyway; `infra` para Docker, Nginx, Railway, Render e scripts de ambiente. |

## 4. Módulos Funcionais do Apex Gestor

Somente módulos comprovados no código-fonte e nas migrations Flyway (`V1` a `V18`):

- `financeiro` (DRE gerencial, fluxo de caixa, indicadores, contas a pagar/receber, orçamento empresarial multi-filial, AdmCalc)
- `operacional` (núcleo integrado de caixa, movimentação de estoque, auditoria e privacidade LGPD)
- `caixa` (sessões, abertura/fechamento, sangria/suprimento, resumo por forma de pagamento)
- `estoque` (movimentações, grupos de produto, baixa e inventário)
- `vendas` / `pdv` (pedidos, itens, devoluções, pagamentos mistos, dashboard de vendedor)
- `cadastros` / `clientes` / `fornecedores` / `produtos` (CRUD unificado Tier A/B/C, endereços, condições de pagamento)
- `seguranca` / `autenticacao` (Spring Security, JWT, RBAC, SoD, CodeQL, CSP/CSRF/SSRF)
- `licenciamento` (entitlements SaaS, planos, `LicenseBootstrapFilter`, ativação por dispositivo)
- `ecommerce` (carrinho B2C `B2cCartController`, enriquecimento de catálogo)
- `design-system` (componentes `shared/ui`, sidebar responsiva, protótipo Bootstrap)
- `monorepo` / `servidor` / `orquestracao` / `mysql` / `der` (módulos técnicos de infraestrutura e banco)

## 5. Edições e Versões (`release/*`)

As diferenças entre edições comerciais (planos SaaS, licenciamento de módulos e feature flags por tenant via `TenantFeatureController` e `LicenseService`) são controladas na base compartilhada. As branches `release/v3.0.0-*` a `release/v5.0.0-*` registram exclusivamente os marcos históricos já estabilizados no repositório.
