# ANÁLISE DE IMPACTO E COMPONENTES CRÍTICOS (BLAST RADIUS) — Apex_Gestor_APP

Gerado e sincronizado pelo motor **Understand Anything** (`F:\ai-agent-engineering\scripts\understand-project.mjs`) a partir de `.ua/knowledge-graph.json` (Commit: `2c66f7218d27dc87843328081c6b52701fb5e31d`).

## 1. Componentes de Maior Acoplamento (Hubs Centrais Reais)

| Componente | Camada | Consumidores Diretos (In-Degree) | Risco de Modificação | Ação Obrigatória Antes de Editar |
|---|---|---|---|---|
| `Apex_Gestor/src/app/core/models.ts` | UI | **103** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex_Gestor/src/app/core/auth.service.ts` | SECURITY | **74** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex_Gestor/src/app/core/apex-api.service.ts` | SERVICE | **71** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex_Gestor/src/app/core/session.service.ts` | SERVICE | **64** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex_Gestor/src/app/core/ui/dialog.service.ts` | SERVICE | **53** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex_Gestor/src/app/core/ui/toast.service.ts` | SERVICE | **53** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex-Gestordemo/src/main/java/com/Apex/Apex_Gestordemo/security/ApexPermission.java` | SECURITY | **44** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex-Gestordemo/src/main/java/Service/AuthorizationService.java` | SECURITY | **37** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex-Gestordemo/src/main/java/Service/TenantScopeService.java` | SERVICE | **37** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex_Gestor/src/app/core/crud-list-state.ts` | UI | **36** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex-Gestordemo/src/main/java/Model/StatusConfiabilidadeIndicador.java` | DATA | **35** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |
| `Apex-Gestordemo/src/main/java/Model/GrupoDreGerencial.java` | DATA | **34** | **CRÍTICO** | Validar consumidores upstream e executar suíte de testes da camada |

## 2. Protocolo de Atualização Incremental

Sempre que arquivos forem criados ou modificados no repositório:

```powershell
node F:\ai-agent-engineering\scripts\understand-project.mjs --project f:\Apex_Gestor_APP --incremental
```

O motor reutiliza o cache `.ua/parse-cache.json` (`mtimeMs` + `size` + `SHA-256`) e reprocessa apenas os arquivos modificados.
