# Guia de deploy público — Apex Gestor Demo

Status em 2026-12-08: preparação técnica concluída nesta filial; publicação pública ainda depende da autenticação manual nos provedores e da configuração de secrets/variables. Este ambiente é demo/homologação, não produção comercial.

## Escopo

- Branch de publicação: `deploy/apex-gestor-demo-cloud`.
- PR de referência: [#33](https://github.com/Yuri-TaiyouShield/Apex_Gestor_APP/pull/33).
- Frontend: Angular/Ionic em Cloudflare Pages Direct Upload.
- Proxy: Pages Function em `/api/*` e `/actuator/health`.
- Backend: Spring Boot 4 em Render Free, imagem Docker.
- Banco: TiDB Cloud Starter MySQL-compatible, com TLS.
- Dados: exclusivamente fictícios e identificados como homologação.
- Domínio: somente `pages.dev`/`onrender.com`; não comprar domínio.

## Ordem de provisionamento

### 1. Criar o banco TiDB

1. Criar uma instância MySQL-compatible Starter dedicada ao demo.
2. Manter o limite de gasto em zero quando essa opção estiver disponível.
3. Criar um schema exclusivo, por exemplo `apex_gestor_demo`, e um usuário exclusivo do demo. Não usar `root`.
4. Copiar do painel a URL oficial com host, porta, schema e TLS. A aplicação usa `sslMode=VERIFY_IDENTITY`; não trocar por `useSSL=false`.
5. Não executar `DROP`, reset ou migração destrutiva. O Flyway aplica somente `classpath:db/migration-tidb`.

### 2. Criar o serviço Render

1. No Render, criar um Blueprint a partir do repositório `Yuri-TaiyouShield/Apex_Gestor_APP` e desta branch.
2. Usar `render.yaml`, região Ohio, plano Free e health check `/actuator/health`.
3. Preencher as variáveis da seção [ENVIRONMENT_VARIABLES.md](ENVIRONMENT_VARIABLES.md). Os valores secretos devem ser digitados no painel e nunca commitados.
4. Definir `APEX_CORS_ALLOWED_ORIGINS` com a origem exata do Pages. Não usar `*`.
5. Criar o Deploy Hook do serviço e armazená-lo apenas como secret GitHub `RENDER_DEPLOY_HOOK_URL`.
6. O Blueprint usa `autoDeployTrigger: off`: o workflow publica o backend somente depois dos gates.

### 3. Criar o projeto Cloudflare Pages

1. Criar o projeto Direct Upload chamado `apex-gestor-demo`.
2. A publicação é feita pelo workflow via Wrangler, a partir de `Apex_Gestor`.
3. O diretório `Apex_Gestor/functions` precisa permanecer na raiz do projeto durante o comando Wrangler; assim a Pages Function do proxy é compilada/enviada junto com os assets.
4. Em Settings → Variables and Secrets, configurar `APEX_API_ORIGIN` como a URL HTTPS do serviço Render. Configurar o escopo Preview para o branch de demo e Production somente se o projeto também for promovido a produção de demonstração.
5. Após obter a URL final do Pages, configurar essa URL exata em `APEX_CORS_ALLOWED_ORIGINS` no Render e reiniciar/redeployar o backend.

### 4. Configurar o GitHub Actions

No repositório, adicionar os três secrets e uma variable listados em [ENVIRONMENT_VARIABLES.md](ENVIRONMENT_VARIABLES.md). O workflow falha explicitamente se qualquer um estiver ausente.

Depois, disparar:

```powershell
gh workflow run deploy-demo-cloud.yml --ref deploy/apex-gestor-demo-cloud
gh run list --workflow deploy-demo-cloud.yml --branch deploy/apex-gestor-demo-cloud --limit 1
```

O fluxo executa auditorias, lint, testes Angular, build demo, testes Maven, empacotamento Docker, upload no Pages, Deploy Hook no Render e verificação do health através do proxy Pages.

### 5. Fazer o seed fictício uma única vez

Na primeira subida do backend:

1. Definir `APEX_SEED_HOMOLOGACAO=true`.
2. Definir `APEX_DEMO_SEED_PASSWORD` com uma senha criada pelo responsável, com pelo menos oito caracteres e diferente do segredo local.
3. Aguardar Flyway, seed e `/actuator/health` com status `UP`.
4. Entrar pela interface e confirmar login, permissões e dados de demonstração.
5. Voltar `APEX_SEED_HOMOLOGACAO=false` e remover o valor de `APEX_DEMO_SEED_PASSWORD`.
6. Fazer novo deploy e confirmar que o seed não roda novamente.

## Gate de liberação

Não marcar o demo como pronto para uso público enquanto houver qualquer item abaixo:

- segredo ou URL interna exposta em Git, artefato ou log;
- `APEX_API_ORIGIN` ausente ou não HTTPS;
- CORS amplo;
- seed habilitado após o bootstrap;
- health não confirmado pelo endereço público;
- login e uma operação de leitura/escrita não testados;
- `npm audit` com vulnerabilidade alta sem decisão explícita de tratamento;
- integração MySQL/TiDB remota, E2E ou restauração ainda não verificada.

## Limites do resultado

O demo não é NF-e/NFC-e homologado, não oferece SLA, não substitui backup verificado e não é indicado para dados reais, cartões, documentos fiscais reais ou operação comercial.

