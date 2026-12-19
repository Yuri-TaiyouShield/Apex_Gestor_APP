# Plano de Rollback Seguro — Fase 4.1 (`02cf88a8`)

- **Objetivo:** Garantir reversibilidade determinística sem perda de dados para todas as branches envolvidas, migração Flyway `V30` (`ARC-07`) e ambiente MySQL `8.4.9`.

---

## 1. Pontos de Restauração e Branches Preservadas

| Referência Git | Hash Preservado | Função no Rollback |
|---|---|---|
| `backup/modernizacao-fase4-pre-reconcile` | `1a87f91b` (`1a87f91be930f8be90150d428376ff49a5c296c0`) | Snapshot imutável da Fase 4 imediatamente anterior à reconciliação Git e à Fase 4.1 |
| `feat/modernizacao-integral-apex-gestor` | `1a87f91b` | Branch original da Fase 4 preservada intacta |
| `main` (local) | `a78e8f7d` (`a78e8f7d2e1b692d5a8c7b5ddc588b6121f1d05d`) | Estado local pré-merge |
| `origin/main` (remoto) | `00036415` (`00036415325f3777378d56d239959dbaf53cfade`) | Estado remoto atual da `main` |
| `upgrade/angular-secure-major` | `0567c9de` (`8100de9b` + docs) | Branch auditável isolada da migração Angular `21.2.27` LTS |
| `integration/reconcile-main-fase-4-1` | `02cf88a8` (+ commits docs finais) | Branch candidata consolidada com todas as ondas |

---

## 2. Procedimentos de Rollback Git (Por Cenário)

### 2.1 Rollback Antes do Merge na `main` (Abandonar `integration/reconcile-main-fase-4-1`)
- Nenhuma ação destrutiva é necessária em `main` ou `feat/modernizacao-integral-apex-gestor`, pois ambas permaneceram intocadas:
  ```bash
  git checkout feat/modernizacao-integral-apex-gestor
  git branch --verify backup/modernizacao-fase4-pre-reconcile
  ```

### 2.2 Rollback Seletivo Apenas da Migração Angular `21.2.27` ou do Fix HikariCP
- **Reverter apenas a integração Angular (`98011595`)** (somente se surgir incompatibilidade em ambiente específico):
  ```bash
  git revert -m 1 9801159509fe54ec45ae8cf48dd7d4acdbcd49ce
  npm --prefix Apex_Gestor ci
  ```
- **Reverter apenas `bf86543a` (fix HikariCP `REQUIRES_NEW`):** `git revert bf86543a` (observando que isso reintroduz o deadlock de pool sob saturação `>=25` conexões em `pdv-checkout-load.js`).

### 2.3 Rollback Pós-Merge na `main` (Código / Imagens Docker)
1. **Aplicação Git:** criar revert limpo preservando histórico auditável (nunca `reset --hard` nem force-push em `main`):
   ```bash
   git checkout main
   git revert -m 1 <SHA_DO_MERGE_DA_FASE_4_1_NA_MAIN>
   ```
2. **Containers em Staging/Produção (`deploy-release.yml`):** reimplantar a tag imutável anterior (`ghcr.io/<owner>/apex-gestor-{api,web}:sha-<PREV_12>`).

---

## 3. Rollback de Banco de Dados (`Flyway V30` & Backup/Restore MySQL `8.4.9`)

### 3.1 Análise de Retrocompatibilidade da Migração `V30`
- A migração `V30__estoque_perda_avaria_transferencia_estorno.sql` é **estritamente aditiva/expansiva** sobre `estoque_movimentacao`:
  - Adiciona 6 colunas anuláveis ou com default (`filial_destino_id NULL`, `produto_destino_id NULL`, `movimentacao_relacionada_id NULL`, `estornada BOOLEAN NOT NULL DEFAULT FALSE`, `estornada_em DATETIME NULL`, `estornada_por_usuario_id BIGINT NULL`), 2 índices e 2 FKs opcionais (`NULL`).
  - **Consequência prática:** Se a aplicação voltar para `1a87f91b` (pré-`V30`) sem restaurar backup, os lançamentos normais (`ENTRADA`, `SAIDA`, `AJUSTE`, `TRANSFERENCIA` antiga) continuam inserindo normalmente graças a `DEFAULT FALSE` em `estornada` e nulabilidade das demais colunas — bastando **não** habilitar `hibernate.ddl-auto=validate` estrito se entidades antigas colidirem ou manter `V30` no schema apenas como colunas extras (Hibernate `validate` ignora colunas extras na tabela não mapeadas na entidade!).
- **Reversão física manual da `V30` (apenas em ambiente sem registros `V30` ou antes do tráfego em produção):**
  ```sql
  ALTER TABLE estoque_movimentacao
    DROP FOREIGN KEY fk_estoque_mov_filial_destino,
    DROP FOREIGN KEY fk_estoque_mov_produto_destino,
    DROP INDEX idx_estoque_mov_relacionada,
    DROP INDEX idx_estoque_mov_filial_destino,
    DROP COLUMN filial_destino_id,
    DROP COLUMN produto_destino_id,
    DROP COLUMN movimentacao_relacionada_id,
    DROP COLUMN estornada,
    DROP COLUMN estornada_em,
    DROP COLUMN estornada_por_usuario_id;
  DELETE FROM flyway_schema_history WHERE version = '30';
  ```

### 3.2 Restauração Criptografada e Point-in-Time Recovery (PITR MySQL `8.4.9`)
Validado ao vivo via `scripts/verify-backup-restore.ps1 -UseLocalMySql` (`SHA-256` + `AES-256-GCM` + `.manifest.json`):
1. **Pré-deploy obrigatório:** executar backup criptografado antes de aplicar qualquer release com migração:
   - Linux/CI: `bash scripts/backup-mysql.sh`
   - Windows: `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/backup-mysql.ps1`
2. **Em caso de incidente de dados pós-deploy:** restaurar snapshot pré-deploy e aplicar binlogs até o instante anterior ao erro utilizando `binlogFile` e `binlogPosition` gravados no `.manifest.json`:
   - Linux: `bash scripts/restore-mysql.sh --backup <arquivo.sql.gz.enc> --manifest <arquivo.manifest.json> --stop-datetime "<YYYY-MM-DD HH:MM:SS>"`
   - Windows: `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/restore-mysql.ps1 -BackupFile <arquivo.sql.gz.enc> -ManifestFile <arquivo.manifest.json> -StopDateTime "<YYYY-MM-DD HH:MM:SS>"`
3. **Verificação pós-restore:** conferir integridade das tabelas críticas (`venda`, `caixa_sessao`, `produtos`, `estoque_movimentacao`, `flyway_schema_history`) e saúde `/actuator/health` antes de liberar o proxy reverso.
