# Arquitetura de publicação

```text
Navegador HTTPS
      |
      v
Cloudflare Pages Direct Upload
  Angular/Ionic + SPA fallback
  Pages Function /api/*
  Pages Function /actuator/health
      |  APEX_API_ORIGIN (HTTPS)
      v
Render Web Service Free
  Spring Boot 4 / Java 25
  Docker UID 10001
  JWT + RBAC + CORS exato
  Flyway: db/migration-tidb
      |  MySQL protocol + TLS VERIFY_IDENTITY
      v
TiDB Cloud Starter
  schema exclusivo do demo
```

## Decisões

### Origem única no navegador

O frontend hospedado usa base URL vazia e chama `/api`. A Pages Function encaminha a requisição ao Render. Isso evita expor a origem do backend no código do navegador e deixa o navegador sob uma única origem HTTPS. O backend continua protegido por CORS explícito para a origem pública.

### Função de proxy

`Apex_Gestor/functions/api/[[path]].ts` permite somente os métodos usados pela aplicação, remove cabeçalhos de encaminhamento recebidos do cliente, exige `APEX_API_ORIGIN` HTTPS e não repassa cookies de sessão. Falhas de upstream retornam `502` sem stack trace.

### Estado e sincronização

O estado persistente fica no TiDB. O frontend invalida cache local após escrita e ao recuperar foco/visibilidade; não há promessa de sincronização em tempo real por WebSocket.

### Deploy sequenciado

1. GitHub Actions executa os gates.
2. Wrangler publica o Pages Direct Upload, incluindo a pasta `functions` quando executado na raiz `Apex_Gestor`.
3. O Deploy Hook aciona o Render, que reconstrói a imagem da mesma branch.
4. O workflow verifica `/actuator/health` pela URL pública do Pages.

O Render está com `autoDeployTrigger: off` para não haver um deploy paralelo antes dos gates.

## Isolamento do demo

- banco, schema, usuário e segredos próprios;
- seed com CNPJ/CPF e e-mails fictícios;
- `SPRING_PROFILES_ACTIVE=demo`;
- `JPA_DDL_AUTO=validate`;
- e-mail e RabbitMQ desabilitados;
- actuator limitado a health/info, sem detalhes;
- sem domínio próprio, dados reais ou credenciais em documentação.

