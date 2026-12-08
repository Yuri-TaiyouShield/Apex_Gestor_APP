# Implantação do Apex Gestor 4.0 em Nuvem Gratuita (Ambiente Demo/Staging)

> **Importante:** Este ambiente destina-se exclusivamente a **demonstração e homologação** com dados fictícios. Não deve ser utilizado como ambiente de produção comercial.

> **Fonte operacional:** os runbooks separados e mantidos para esta filial estão em [`docs/deployment/`](deployment/DEPLOYMENT_GUIDE.md). Este documento preserva a visão rápida da arquitetura e das variáveis.

---

## 1. Arquitetura Implantada

```text
[ Navegador / Celular / Tablet (HTTPS) ]
                  |
                  v
[ Cloudflare Pages (Free) ]
  - Frontend Angular 19 / Ionic 8 (variante administrativa `staff`)
  - SPA fallback + Cache-Control + X-Robots-Tag: noindex, nofollow
  - Pages Functions Proxy (/api/* e /actuator/health -> APEX_API_ORIGIN)
                  |
                  v  (HTTPS)
[ Render Web Service (Free — 512 MB RAM) ]
  - Backend Java 25 / Spring Boot 4 (`SPRING_PROFILES_ACTIVE=demo`)
  - JVM limitada: -XX:MaxRAMPercentage=65.0 -XX:MaxMetaspaceSize=128m -Xss512k
  - Flyway (`classpath:db/migration-tidb`) + Hibernate Envers + JWT + RBAC
                  |
                  v  (MySQL Protocol + TLS sslMode=VERIFY_IDENTITY)
[ TiDB Cloud Starter (Free — MySQL-compatible) ]
  - Banco exclusivo: `apex_gestor_demo`
  - Pool HikariCP: max 5 conexões, min-idle 1, max-lifetime 240s
```

### Fonte Única da Verdade e Sincronização
- **Persistência centralizada:** Todas as plataformas (Web Admin, Web Cliente, Desktop Electron, Android Staff/Cliente) apontam para a mesma API HTTPS central e o mesmo banco `apex_gestor_demo`.
- **Sincronização entre sessões:**
  - Operações de escrita invalidam imediatamente o cache local no `ApexApiService`.
  - Ao retornar o foco ou visibilidade para a aba/aplicativo (`focus` / `visibilitychange`, com throttle de 10s), o `ApexApiService` limpa o `listCache` para buscar dados atualizados na próxima leitura (**sincronização ao recuperar foco e após nova consulta**, não tempo real via WebSocket).

---

## 2. Serviços Utilizados e Limitações do Plano Gratuito

| Camada | Provedor / Plano | Recursos e Limitações Oficiais |
| :--- | :--- | :--- |
| **Frontend + Proxy** | **Cloudflare Pages (Free)** | Assets estáticos não são cobrados; 500 builds/mês; Pages Functions compartilham a cota de requisições do Workers Free. A função de proxy conta como execução e não deve ser tratada como banda/API ilimitada. |
| **Backend API** | **Render Web Service (Free)** | 512 MB RAM, CPU compartilhada, 750 horas/mês por workspace. **Hiberna após 15 minutos sem tráfego**; o primeiro acesso após hibernação leva ~50–60s (*cold start*). |
| **Banco de Dados** | **TiDB Cloud Starter (Free)** | Compatível com MySQL; a cota gratuita documentada por instância inclui 5 GiB de armazenamento row-based, 5 GiB columnar e 50 milhões de RUs/mês. Ao atingir a cota, novas conexões podem ser negadas até o reset ou aumento de quota. Não suporta `CREATE PROCEDURE` / `DELIMITER` (mitigado com `classpath:db/migration-tidb`). |

> **Nota sobre mecanismos artificiais de ping:** Conforme política da plataforma e diretrizes do projeto, **não** devem ser utilizados scripts ou serviços externos de ping contínuo para impedir a hibernação do plano gratuito do Render.

---

## 3. Variáveis de Ambiente Necessárias

### 3.1 Render (Backend — `SPRING_PROFILES_ACTIVE=demo`)

| Variável | Obrigatória | Exemplo / Valor Recomendado | Observação |
| :--- | :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | Sim | `demo` | Ativa `application-demo.properties` |
| `PORT` | Automática | `8080` | Injetada automaticamente pelo Render |
| `DB_URL` | Sim | `jdbc:mysql://<host>:4000/apex_gestor_demo?sslMode=VERIFY_IDENTITY&useSSL=true&serverTimezone=UTC` | Copiar do painel TiDB Cloud Starter |
| `DB_USERNAME` | Sim | `<prefixo>.apex_demo_user` | Usuário dedicado (não usar `root` se houver usuário restrito) |
| `DB_PASSWORD` | Sim | *(Secret)* | Senha forte exclusiva do banco demo |
| `JWT_SECRET` | Sim | *(Secret ≥ 32 chars, sem espaços)* | Ex.: `openssl rand -base64 48` |
| `PRIVACY_HASH_PEPPER` | Sim | *(Secret exclusivo)* | Obrigatório no perfil `demo` (fail-closed) |
| `APEX_CORS_ALLOWED_ORIGINS` | Sim | `https://<seu-projeto>.pages.dev` | Origem exata do Cloudflare Pages (proibido `*`) |
| `JPA_DDL_AUTO` | Sim | `validate` | Nunca usar `update` em ambiente remoto |
| `FLYWAY_ENABLED` | Sim | `true` | Migrations via `classpath:db/migration-tidb` |
| `DB_POOL_MAX` | Não | `5` | Padrão do perfil `demo` |
| `DB_POOL_MIN_IDLE` | Não | `1` | Padrão do perfil `demo` |
| `APEX_EMAIL_ENABLED` | Não | `false` | Desabilitado no demo |
| `APEX_RABBIT_ENABLED` | Não | `false` | Desabilitado no demo |
| `APEX_SEED_HOMOLOGACAO` | Bootstrap | `true` (apenas 1ª subida) -> `false` | Popula empresa, produtos e contas fictícias |
| `APEX_DEMO_SEED_PASSWORD` | Se seed=`true` | *(Secret ≥ 8 chars)* | Obrigatório quando `APEX_SEED_HOMOLOGACAO=true` |

### 3.2 Cloudflare Pages (Frontend + Proxy)

| Variável | Obrigatória | Valor |
| :--- | :--- | :--- |
| `APEX_API_ORIGIN` | Sim | URL HTTPS do Render (ex.: `https://apex-gestor-demo-api.onrender.com`) |

### 3.3 GitHub Actions Secrets & Variables (`.github/workflows/deploy-demo-cloud.yml`)

- **Secrets:**
  - `CLOUDFLARE_API_TOKEN` (permissão *Cloudflare Pages: Edit*)
  - `CLOUDFLARE_ACCOUNT_ID`
  - `RENDER_DEPLOY_HOOK_URL` (Deploy Hook do serviço no Render)
- **Variables:**
  - `DEMO_FRONTEND_URL` (ex.: `https://apex-gestor-demo.pages.dev`)

---

## 4. Provisionamento Passo a Passo (Ações Manuais nos Painéis)

### 4.1 Banco de Dados (TiDB Cloud Starter)
1. Acessar [pingcap.com/tidb-cloud](https://www.pingcap.com/tidb-cloud/) e criar uma instância **Starter** (Free, limite de gastos = `$0`, sem cartão).
2. No SQL Editor / console do cluster:
   ```sql
   CREATE DATABASE IF NOT EXISTS apex_gestor_demo CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER IF NOT EXISTS '<prefixo>.apex_demo_user'@'%' IDENTIFIED BY '<SENHA_FORTE>';
   GRANT ALL PRIVILEGES ON apex_gestor_demo.* TO '<prefixo>.apex_demo_user'@'%';
   FLUSH PRIVILEGES;
   ```
3. Baixar/usar a string de conexão TLS oficial com `sslMode=VERIFY_IDENTITY`.

### 4.2 Backend (Render Free)
1. Acessar [render.com](https://render.com/) -> **New +** -> **Blueprint** (ou **Web Service** conectado ao repositório `Yuri-TaiyouShield/Apex_Gestor_APP`, branch `deploy/apex-gestor-demo-cloud`).
2. Usar `render.yaml` (Dockerfile `./Apex-Gestordemo/Dockerfile`, plano **Free**, health check `/actuator/health`).
3. Preencher os secrets da Seção 3.1. Na **primeira inicialização**, definir `APEX_SEED_HOMOLOGACAO=true` e `APEX_DEMO_SEED_PASSWORD=<senha_demo>`.
4. Após confirmar que o seed executou e o `/actuator/health` retornou `{"status":"UP"}`, alterar `APEX_SEED_HOMOLOGACAO=false` e remover `APEX_DEMO_SEED_PASSWORD`.

### 4.3 Frontend (Cloudflare Pages)
1. Acessar [pages.cloudflare.com](https://pages.cloudflare.com/) -> **Create application** -> **Pages** -> **Direct Upload**. A função em `Apex_Gestor/functions` exige publicação via Wrangler; upload por arrastar arquivos no painel não compila a pasta `functions`.
2. Configurar:
   - **Project name:** `apex-gestor-demo`
   - **Upload:** feito pelo workflow GitHub Actions, que executa o build e o Wrangler a partir de `Apex_Gestor`
   - **Branch de publicação:** `deploy/apex-gestor-demo-cloud`
3. Em **Settings -> Environment variables**, adicionar `APEX_API_ORIGIN` com a URL HTTPS do Render.

---

## 5. Operação, Atualização, Rollback e Backup

- **Publicação e Atualização:** Todo `push` na branch `deploy/apex-gestor-demo-cloud` dispara `.github/workflows/deploy-demo-cloud.yml`, que executa auditorias estáticas, lint, testes, `build:web:demo`, testes Maven, validação Docker e publica no Cloudflare Pages e Render somente quando os secrets estiverem configurados. O Render usa `autoDeployTrigger: off` para evitar deploy duplicado; a publicação ocorre pelo Deploy Hook após os gates.
- **Rollback:**
  - **Frontend:** No painel do Cloudflare Pages (*Deployments*), clicar em *Rollback to this deployment* em qualquer versão anterior.
  - **Backend:** No painel do Render, reverter o commit na branch `deploy/apex-gestor-demo-cloud` ou usar *Rollback* no histórico de deploys.
- **Backup e Restauração:** No TiDB Cloud Starter, utilizar o recurso de exportação/snapshot do painel ou `mysqldump --ssl-mode=VERIFY_IDENTITY` contra o banco `apex_gestor_demo`.
- **Desativação do Ambiente:** Pausar/excluir o Web Service no Render, excluir o projeto no Cloudflare Pages e excluir o cluster Starter no TiDB Cloud.
