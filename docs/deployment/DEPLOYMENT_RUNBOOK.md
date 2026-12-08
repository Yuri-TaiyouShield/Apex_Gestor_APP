# Runbook operacional

## Antes de publicar

```powershell
Set-Location F:\Apex_Gestor_APP_demo
git status --short --branch
git log -1 --oneline
gh pr checks 33
```

Confirmar manualmente no painel que TiDB, Render e Pages pertencem ao ambiente demo correto. Não copiar tokens para o terminal compartilhado ou para o chat.

## Publicação normal

1. Fazer push somente da branch `deploy/apex-gestor-demo-cloud` após revisão.
2. Acompanhar o workflow `Deploy Demo Cloud`.
3. Confirmar que `Quality Gates`, `Validate Cloud Deployment Configuration`, `Deploy Frontend`, `Trigger Backend Deploy` e `Verify Remote Health` terminaram com sucesso.
4. Abrir a URL de `DEMO_FRONTEND_URL` em janela anônima.
5. Testar login com uma conta fictícia, uma leitura, uma gravação reversível e logout.
6. Verificar no Render logs sem stack trace ou segredo e no TiDB que as migrations terminaram.

## Disparo manual

```powershell
gh workflow run deploy-demo-cloud.yml --ref deploy/apex-gestor-demo-cloud
gh run list --workflow deploy-demo-cloud.yml --branch deploy/apex-gestor-demo-cloud --limit 5
```

Se `Validate Cloud Deployment Configuration` falhar, seguir a lista de nomes exibida no log. Não contornar removendo o job.

## Cold start esperado

O serviço Free do Render pode hibernar após inatividade. O primeiro acesso pode demorar; aguardar o health check antes de repetir operações de escrita. Não instalar ping artificial nem criar monitoramento externo para manter o serviço acordado.

## Diagnóstico por sintoma

| Sintoma | Verificação | Ação segura |
|---|---|---|
| Página abre, login retorna `502` | `APEX_API_ORIGIN`, URL Render e logs do Pages | corrigir a variável e fazer novo deploy |
| CORS bloqueia a chamada | origem exata em `APEX_CORS_ALLOWED_ORIGINS` | atualizar variável e reiniciar Render |
| Health `DOWN` | logs de startup, DB_URL e status TiDB | corrigir conexão/TLS; não mudar para `ddl-auto=update` |
| Seed falha | password temporário com 8+ caracteres e schema vazio/compatível | corrigir secret, repetir bootstrap controlado e desabilitar depois |
| Workflow para na configuração | secrets/variable ausentes | cadastrar no GitHub; nunca inserir valores no YAML |
| Vulnerabilidade alta no audit | `npm audit --omit=dev --audit-level=high` | tratar/atualizar dependência e repetir gates; não usar `npm audit fix --force` sem revisão |

