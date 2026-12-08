# Rollback e recuperação

## Frontend Cloudflare Pages

1. Abrir o projeto `apex-gestor-demo` → Deployments.
2. Identificar a última implantação comprovadamente saudável.
3. Usar a ação de rollback daquela implantação e confirmar o ambiente (Preview/Production).
4. Repetir health, login e uma leitura pelo endereço público.

Se o rollback do painel não estiver disponível, reverter o commit por uma nova mudança revisada na branch de deploy e deixar o workflow executar os gates. Não usar `git reset --hard` nem force push.

## Backend Render

1. Abrir o serviço `apex-gestor-demo-api` → Deploys.
2. Selecionar a última implantação saudável e usar Rollback.
3. Confirmar `/actuator/health` via Pages, login e logs.

Como alternativa, criar um revert normal na branch e disparar o workflow. O Render deve permanecer com auto-deploy desligado para evitar corrida com o Deploy Hook.

## Banco de dados

- Não existe rollback automático de migration neste runbook.
- Não apagar schema, resetar cluster ou executar `DROP` sem aprovação explícita.
- Para uma migration defeituosa, parar novas publicações, preservar evidências e preparar uma migration corretiva forward-only.
- Restauração depende de um export/snapshot realmente disponível no plano e de um teste de restauração separado; não declarar backup verificado apenas porque o painel oferece exportação.

## Segredos após incidente

Se houver suspeita de exposição, rotacionar no provedor: `JWT_SECRET`, `PRIVACY_HASH_PEPPER`, `DB_PASSWORD`, token Cloudflare e Deploy Hook Render. Depois invalidar sessões conforme o comportamento do backend e executar o fluxo de validação completo.

