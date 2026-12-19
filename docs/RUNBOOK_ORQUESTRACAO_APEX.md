# Runbook SRE Apex Gestor v4.0

Este runbook valida a subida sincronizada do ecossistema Apex Gestor: MySQL, RabbitMQ, API Spring Boot, Web Angular/Ionic e artefatos Desktop/Mobile. Os apps Mobile e Desktop usam o mesmo cliente Angular e herdam a espera ativa da API antes das chamadas iniciais.

## 1. Subir tudo com um unico comando

Na raiz do repositorio:

```bash
docker compose up -d --build
```

Ordem garantida por healthchecks:

1. `apex-db` inicia primeiro e precisa responder ao `mysqladmin ping`.
2. `backend-api` so inicia depois de `apex-db` estar saudavel (`service_healthy`).
3. Camada web Nginx ou `ng serve` aguarda `backend-api` responder `UP` em `/actuator/health`.

Portas padrao:

- Banco MySQL: `localhost:2705`
- RabbitMQ: `localhost:5672`
- RabbitMQ Management: `http://localhost:15672`
- API Spring Boot: `http://localhost:8080`
- Web cliente/gestor: `http://localhost:4200`

Licencas demo disponiveis no Compose:

- `APEX-DEMO-ALL`: todos os apps.
- `APEX-DEMO-DESKTOP`: somente Desktop.
- `APEX-DEMO-EMPRESA`: somente Mobile Empresa.
- `APEX-DEMO-CLIENTE`: somente Mobile Cliente.
- `APEX-DEMO-WEB`: somente Web Cliente.
- `APEX-DEMO-DUO`: Desktop + Mobile Empresa.
- `APEX-DEMO-TRIO`: Desktop + Mobile Empresa + Web Cliente.

Para emitir licencas reais, defina `APEX_LICENSE_CATALOG` antes de subir o backend:

```bash
APEX_LICENSE_CATALOG="CLIENTE-GERAL|all|5|365;CLIENTE-PDV|desktop|1|365;CLIENTE-DUO|desktop+mobile-staff|2|365"
docker compose up -d --build
```

Na v4, o schema passa a ser versionado por Flyway em `Apex-Gestordemo/src/main/resources/db/migration`. Bancos ja existentes sao baselined automaticamente e recebem as migracoes novas; se voce estiver atualizando uma base antiga manualmente, mantenha backup antes de subir a API.

## 2. Validar saude da pilha

```bash
docker compose ps
docker compose exec apex-db sh -lc 'MYSQL_PWD="$MYSQL_PASSWORD" mysqladmin ping -h 127.0.0.1 -u"$MYSQL_USER" --silent'
docker compose exec rabbitmq rabbitmq-diagnostics -q ping
curl http://localhost:8080/actuator/health
curl http://localhost:4200/healthz
curl http://localhost:4200/actuator/health
```

Resultado esperado para a API:

```json
{"status":"UP","components":{"database":{"status":"UP"}}}
```

O endpoint `/api/produtos` deve responder `402`, `401` ou `403` sem licenca/token. Isso confirma que a API esta online e protegida:

```bash
curl -i http://localhost:8080/api/produtos
```

O modulo financeiro avancado fica em `http://localhost:4200/finance`. Para testar a API diretamente, valide primeiro uma licenca em `/api/licenses/validate`, faca login com um perfil `financeiro`, `gestor`, `auditor` ou `admin`, e chame:

```bash
curl -i http://localhost:8080/api/financeiro/calculos/admcalc
```

Sem token ou role adequada, o esperado e `401` ou `403`.

## 3. Validar Flyway, Envers e outbox de documentos

```bash
docker compose exec apex-db sh -lc 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE" -e "select installed_rank, version, description, success from flyway_schema_history order by installed_rank;"'
docker compose exec apex-db sh -lc 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE" -e "show tables like '\''%_AUD'\'';"'
docker compose exec apex-db sh -lc 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE" -e "select count(*) from audit_revision;"'
```

Ao assinar um documento financeiro, o backend grava:

- linha de negocio em `financial_digital_document`;
- trilha funcional em `financial_audit_event`;
- evento de entrega em `financial_document_outbox`;
- revisoes forenses em tabelas `_AUD`, com usuario/IP em `audit_revision`.

## 4. Validar que o frontend aguarda o backend

1. Derrube somente a API:

```bash
docker compose stop backend-api
```

2. Abra `http://localhost:4200` e navegue pelo sistema.
3. Tente login, dashboard ou qualquer tela que chame `/api`.
4. As requisicoes ficam aguardando `/actuator/health` voltar para `UP`, evitando `Connection refused` e tela branca.
5. Suba a API novamente:

```bash
docker compose up -d backend-api
```

6. Quando a API voltar a `UP`, as novas chamadas seguem normalmente.

Para acompanhar:

```bash
docker compose logs -f apex-db backend-api
```

## 5. Simular falhas de resiliencia

Banco indisponivel:

```bash
docker compose stop apex-db
docker compose ps
curl -i http://localhost:8080/actuator/health
```

Resultado esperado: backend fica `unhealthy` ou retorna `DOWN` ate o banco voltar.

Recuperacao:

```bash
docker compose up -d apex-db
docker compose up -d backend-api
docker compose ps
```

API indisponivel:

```bash
docker compose stop backend-api
curl -i http://localhost:8080/actuator/health
```

Resultado esperado: o proxy web falha enquanto a API esta fora, mas o app nao dispara login/dashboard antes da saude voltar.

Mensageria indisponivel (quando profile opcional `messaging` estiver habilitado):

```bash
docker compose stop rabbitmq
docker compose up -d backend-api
docker compose ps
```

Resultado esperado: o outbox transacional preserva eventos em banco (`financial_document_outbox`) mesmo quando RabbitMQ esta desabilitado (`APEX_MESSAGING_RABBIT_ENABLED=false`).

## 6. Validacoes locais recomendadas

Backend:

```bash
node scripts/audit-spring-data-jpa.cjs
node scripts/audit-no-secrets.cjs
cd Apex-Gestordemo
./mvnw test
./mvnw -Dtest=PdvVendaEstoqueEnversIntegrationTests test
./mvnw -DskipTests package
```

Frontend:

```bash
cd Apex_Gestor
npm ci --legacy-peer-deps
npm audit --omit=dev --audit-level=high
npm run lint
npm run test -- --watch=false --browsers=ChromeHeadless
npm run build:web:client:secure
npm run build:electron:secure:dir
npm run wait:api
```

Compose:

```bash
docker compose config
docker compose up -d --build
docker compose ps
docker compose down -v --remove-orphans
```

## 7. Testar executaveis publicados

Baixe sempre a release mais recente:

```text
https://github.com/Yuri-TaiyouShield/Apex_Gestor_APP/releases/latest
```

Pacotes esperados:

- `apex-gestor-app-site-web-vX.Y.Z.zip` com `App Site Web`.
- `apex-gestor-app-desktop-vX.Y.Z.zip` com `App Desktop`.
- `apex-gestor-app-mobile-empresa-vX.Y.Z.zip` com `App Mobile Empresa`.
- `apex-gestor-app-mobile-cliente-vX.Y.Z.zip` com `App Mobile Cliente`.

Antes de abrir Desktop ou Mobile, confirme que a API local esta saudavel:

```bash
curl http://localhost:8080/actuator/health
```

Desktop e Mobile usam `http://localhost:8080` como padrao local. Em outro servidor, altere a URL na tela `Configuracoes`.
