# Checklist de segurança do deploy

## Código e cadeia de build

- [ ] Branch correta e revisão da PR concluída.
- [ ] `audit-no-secrets.cjs` passou.
- [ ] `audit-spring-data-jpa.cjs` passou.
- [ ] `npm ci`, lint, testes Angular e build demo passaram.
- [ ] testes Maven e empacotamento passaram.
- [ ] build Docker passou em CI.
- [ ] `npm audit --omit=dev --audit-level=high` sem vulnerabilidades altas, ou existe decisão explícita e registrada para o bloqueio.
- [ ] SonarCloud/CodeQL e demais checks obrigatórios passaram.

## Runtime e rede

- [ ] imagem final roda como UID não privilegiado (`10001:10001`).
- [ ] `SPRING_PROFILES_ACTIVE=demo`.
- [ ] `JPA_DDL_AUTO=validate`.
- [ ] Flyway habilitado e usando migrations TiDB.
- [ ] `DB_URL` usa TLS com verificação de identidade.
- [ ] `APEX_API_ORIGIN` é HTTPS e aponta para o Render correto.
- [ ] CORS contém somente a origem pública exata.
- [ ] health não expõe detalhes de banco ou stack trace.
- [ ] e-mail e RabbitMQ permanecem desligados.

## Dados e credenciais

- [ ] nenhum dado real, CPF/CNPJ real, cartão ou credencial real foi usado.
- [ ] usuário do banco é dedicado e não é `root`.
- [ ] JWT secret e privacy pepper são exclusivos e não aparecem em logs.
- [ ] seed só foi ativado no primeiro bootstrap.
- [ ] `APEX_DEMO_SEED_PASSWORD` foi removido depois do bootstrap.
- [ ] contas de demo têm escopo fictício e permissões testadas.

## Operação

- [ ] health foi verificado pelo URL público do Pages, não somente pelo Render.
- [ ] login, leitura, escrita reversível e logout foram testados.
- [ ] rollback frontend/backend foi localizado no painel.
- [ ] backup/restore foi classificado como verificado, pendente ou não suportado; nunca presumido.
- [ ] limites de custo dos três provedores foram registrados.

Este checklist não concede status de produção. O ambiente continua sendo demo/homologação até que os gates de produção sejam cumpridos separadamente.

