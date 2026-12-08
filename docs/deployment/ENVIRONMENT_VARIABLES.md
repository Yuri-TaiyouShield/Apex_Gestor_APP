# Variáveis e secrets

Os nomes abaixo são a fonte de verdade do ambiente demo. Valores entre `<...>` são placeholders e não devem ser commitados.

## Render

| Nome | Tipo | Valor/critério |
|---|---|---|
| `PORT` | valor | `8080` (o Render também injeta a porta) |
| `SPRING_PROFILES_ACTIVE` | valor | `demo` |
| `JPA_DDL_AUTO` | valor | `validate` |
| `FLYWAY_ENABLED` | valor | `true` |
| `APEX_SECURITY_REQUIRE_AUTH` | valor | `true` |
| `APEX_EMAIL_ENABLED` | valor | `false` |
| `APEX_RABBIT_ENABLED` | valor | `false` |
| `DB_POOL_MAX` | valor | `5` |
| `DB_POOL_MIN_IDLE` | valor | `1` |
| `DB_URL` | secret/variável protegida | URL JDBC TiDB oficial, com TLS e schema exclusivo |
| `DB_USERNAME` | secret | usuário dedicado do schema demo |
| `DB_PASSWORD` | secret | senha exclusiva do usuário demo |
| `JWT_SECRET` | secret | segredo forte, aleatório e exclusivo do ambiente |
| `PRIVACY_HASH_PEPPER` | secret | pepper forte e exclusivo do ambiente |
| `APEX_CORS_ALLOWED_ORIGINS` | secret/variável protegida | origem HTTPS exata do Pages, sem barra final e sem `*` |
| `APEX_SEED_HOMOLOGACAO` | valor | `false`; alterar para `true` somente no bootstrap |
| `APEX_DEMO_SEED_PASSWORD` | secret temporário | somente durante o bootstrap; remover depois |

`APEX_JWT_ISSUER` e `APEX_JWT_AUDIENCE` têm defaults seguros no perfil demo (`apex-gestor` e `apex-api`) e só precisam ser definidos se houver uma decisão explícita de customização.

## Cloudflare Pages

| Nome | Tipo | Valor/critério |
|---|---|---|
| `APEX_API_ORIGIN` | variável protegida do Pages | URL HTTPS do Render, sem caminho `/api` |

Configurar a variável no ambiente Preview do branch de demo. Se o projeto tiver uma implantação Production separada, configurar o valor correspondente também nesse escopo.

## GitHub Actions

Adicionar em Settings → Secrets and variables → Actions:

### Secrets

- `CLOUDFLARE_API_TOKEN`: token mínimo para editar Pages no account correto.
- `CLOUDFLARE_ACCOUNT_ID`: account ID do Cloudflare, não um token.
- `RENDER_DEPLOY_HOOK_URL`: URL secreta do Deploy Hook do serviço Render.

### Variables

- `DEMO_FRONTEND_URL`: URL pública que será verificada, por exemplo `https://<projeto>.pages.dev`.

Não adicionar `DB_PASSWORD`, `JWT_SECRET`, `PRIVACY_HASH_PEPPER` ou `APEX_DEMO_SEED_PASSWORD` ao GitHub Actions. Eles pertencem ao cofre de secrets do Render.

