#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"

ENV_FILE=""
MODE="auto"
CONTAINER_NAME=""
SOURCE_DB=""
TARGET_HOST=""
TARGET_PORT=""
EPHEMERAL_CONTAINER=0
LOCAL_MYSQL=0
KEEP_ARTIFACTS=0

usage() {
  cat <<'EOF'
Uso: verify-backup-restore.sh [opcoes]
  --env-file <arquivo>      Arquivo .env alternativo
  --mode <auto|native|container>
  --container <nome>        Container MySQL alvo
  --database <nome>         Banco de origem
  --host <host>               Host MySQL alvo (modo native)
  --port <porta>              Porta MySQL alvo (modo native)
  --local-mysql             Drill isolado no MySQL 8.4 local (apex_backup_drill_src -> apex_backup_drill_dst)
  --ephemeral-container     Sobe container MySQL 8.4 efemero com seed para drill isolado
  --keep-artifacts          Preserva arquivos temporarios apos o drill
  -h, --help                Exibe esta ajuda
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --env-file) ENV_FILE="$2"; shift 2 ;;
    --mode) MODE="$2"; shift 2 ;;
    --container) CONTAINER_NAME="$2"; shift 2 ;;
    --database) SOURCE_DB="$2"; shift 2 ;;
    --host) TARGET_HOST="$2"; shift 2 ;;
    --port) TARGET_PORT="$2"; shift 2 ;;
    --local-mysql) LOCAL_MYSQL=1; shift ;;
    --ephemeral-container) EPHEMERAL_CONTAINER=1; shift ;;
    --keep-artifacts) KEEP_ARTIFACTS=1; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Opcao desconhecida: $1" >&2; usage >&2; exit 2 ;;
  esac
done

if [[ "$LOCAL_MYSQL" -eq 1 && "$EPHEMERAL_CONTAINER" -eq 1 ]]; then
  echo "--local-mysql e --ephemeral-container sao mutuamente exclusivos." >&2
  exit 2
fi

if [[ "$LOCAL_MYSQL" -eq 1 && ( -n "$CONTAINER_NAME" || "$MODE" == "container" ) ]]; then
  echo "--local-mysql nao pode ser combinado com --container ou --mode container." >&2
  exit 2
fi

STAMP="$(date +%Y%m%d%H%M%S)"
WORK_DIR="$(mktemp -d "/tmp/apex-backup-drill-${STAMP}.XXXXXX")"
VERIFY_SCHEMA="apex_restore_verify_${STAMP}"
if [[ "$LOCAL_MYSQL" -eq 1 ]]; then
  VERIFY_SCHEMA="apex_backup_drill_dst"
fi
CREATED_CONTAINER=""
DROP_VERIFY_SCHEMA=0
DROP_SOURCE_SCHEMA=0

# Chave efemera apenas para o drill de backup/restore criptografado
export APEX_BACKUP_ENCRYPTION_KEY="$(node -e 'console.log(require("node:crypto").randomBytes(24).toString("hex"))')"

cleanup() {
  if [[ "$DROP_VERIFY_SCHEMA" -eq 1 ]]; then
    run_mysql_sql "DROP DATABASE IF EXISTS \`${VERIFY_SCHEMA}\`;" >/dev/null 2>&1 || true
    echo "[cleanup] Schema temporario '${VERIFY_SCHEMA}' removido."
  fi
  if [[ "$DROP_SOURCE_SCHEMA" -eq 1 ]]; then
    run_mysql_sql "DROP DATABASE IF EXISTS \`${SOURCE_DB}\`;" >/dev/null 2>&1 || true
    echo "[cleanup] Schema temporario '${SOURCE_DB}' removido."
  fi
  if [[ -n "$CREATED_CONTAINER" ]]; then
    docker rm -f "$CREATED_CONTAINER" >/dev/null 2>&1 || true
  fi
  if [[ "$KEEP_ARTIFACTS" -eq 0 ]]; then
    rm -rf "$WORK_DIR"
  fi
}
trap cleanup EXIT

load_env_file() {
  local file="$1"
  [[ -f "$file" ]] || return 0
  while IFS= read -r raw_line || [[ -n "$raw_line" ]]; do
    local line
    line="$(printf '%s' "$raw_line" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
    [[ -z "$line" || "$line" == \#* ]] && continue
    [[ "$line" == export\ * ]] && line="${line#export }"
    [[ "$line" == *=* ]] || continue
    local key="${line%%=*}"
    key="$(printf '%s' "$key" | sed 's/[[:space:]]*$//')"
    [[ "$key" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]] || continue
    [[ -n "${!key:-}" ]] && continue
    local val="${line#*=}"
    val="$(printf '%s' "$val" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
    if [[ "$val" =~ ^\"(.*)\"$ ]] || [[ "$val" =~ ^\'(.*)\'$ ]]; then
      val="${BASH_REMATCH[1]}"
    fi
    export "${key}=${val}"
  done < "$file"
}

if [[ -n "$ENV_FILE" && -f "$ENV_FILE" ]]; then
  load_env_file "$ENV_FILE"
elif [[ -f "${REPO_ROOT}/.env" ]]; then
  load_env_file "${REPO_ROOT}/.env"
fi

if [[ "$EPHEMERAL_CONTAINER" -eq 1 ]]; then
  command -v docker >/dev/null 2>&1 || { echo "Docker necessario para --ephemeral-container." >&2; exit 1; }
  CREATED_CONTAINER="apex-drill-mysql-${STAMP}"
  EPHEMERAL_DB_PW="$(node -e 'console.log(require("node:crypto").randomBytes(18).toString("hex"))')"
  EPHEMERAL_ROOT_PW="$(node -e 'console.log(require("node:crypto").randomBytes(18).toString("hex"))')"
  export DB_NAME="apex_drill_src"
  export DB_USERNAME="apex_app"
  export DB_PASSWORD="$EPHEMERAL_DB_PW"
  export MYSQL_ROOT_PASSWORD="$EPHEMERAL_ROOT_PW"
  export MYSQL_DATABASE="$DB_NAME"
  export MYSQL_USER="$DB_USERNAME"
  export MYSQL_PASSWORD="$EPHEMERAL_DB_PW"
  export CONTAINER_DB_USERNAME="apex_app"
  docker run -d --name "$CREATED_CONTAINER" \
    -e MYSQL_DATABASE \
    -e MYSQL_USER \
    -e MYSQL_PASSWORD \
    -e MYSQL_ROOT_PASSWORD \
    mysql:8.4.0@sha256:dab7049abafe3a0e12cbe5e49050cf149881c0cd9665c289e5808b9dad39c9e0 >/dev/null
  echo "[0/5] Aguardando MySQL 8.4 efemero iniciar..."
  for _ in $(seq 1 45); do
    if MYSQL_PWD="$MYSQL_ROOT_PASSWORD" docker exec -e MYSQL_PWD "$CREATED_CONTAINER" mysqladmin ping -h 127.0.0.1 -uroot --silent >/dev/null 2>&1; then
      break
    fi
    sleep 2
  done
  MODE="container"
  CONTAINER_NAME="$CREATED_CONTAINER"
  SOURCE_DB="$DB_NAME"
fi

if [[ "$LOCAL_MYSQL" -eq 1 ]]; then
  MODE="native"
  SOURCE_DB="${SOURCE_DB:-apex_backup_drill_src}"
fi

SOURCE_DB="${SOURCE_DB:-${DB_NAME:-apex_db}}"
DB_HOST_VAL="${TARGET_HOST:-${DB_HOST:-127.0.0.1}}"
DB_PORT_VAL="${TARGET_PORT:-${DB_PORT:-3306}}"
DB_USER_VAL="${DB_USERNAME:-apex_app}"
DB_PASS_VAL="${DB_PASSWORD:-}"
if [[ "$LOCAL_MYSQL" -eq 1 && -z "$DB_PASS_VAL" && -n "${MYSQL_ROOT_PASSWORD:-}" ]]; then
  DB_USER_VAL="root"
  DB_PASS_VAL="$MYSQL_ROOT_PASSWORD"
fi
ADMIN_USER="${DB_USER_VAL}"
ADMIN_PASS="${DB_PASS_VAL}"

if [[ "$MODE" == "auto" ]]; then
  if [[ -n "$CONTAINER_NAME" ]]; then
    MODE="container"
  elif command -v docker >/dev/null 2>&1 && [[ -n "$(docker ps --filter "label=com.docker.compose.service=apex-db" --filter "status=running" --format '{{.Names}}' 2>/dev/null | head -n 1)" ]]; then
    MODE="container"
    CONTAINER_NAME="$(docker ps --filter "label=com.docker.compose.service=apex-db" --filter "status=running" --format '{{.Names}}' | head -n 1)"
  elif command -v mysql >/dev/null 2>&1; then
    MODE="native"
  else
    echo "Nenhum MySQL nativo ou container em execucao encontrado (use --ephemeral-container ou --local-mysql)." >&2
    exit 1
  fi
fi

if [[ "$MODE" == "container" && -n "${MYSQL_ROOT_PASSWORD:-}" ]]; then
  ADMIN_USER="root"
  ADMIN_PASS="$MYSQL_ROOT_PASSWORD"
elif [[ "$MODE" == "native" && -z "$ADMIN_PASS" && -n "${MYSQL_ROOT_PASSWORD:-}" ]]; then
  ADMIN_USER="root"
  ADMIN_PASS="$MYSQL_ROOT_PASSWORD"
fi

run_mysql_sql() {
  local sql="$1"
  if [[ "$MODE" == "container" ]]; then
    printf '%s\n' "$sql" | MYSQL_PWD="$ADMIN_PASS" docker exec -i -e MYSQL_PWD "$CONTAINER_NAME" mysql --host=127.0.0.1 --port=3306 --user="$ADMIN_USER" --default-character-set=utf8mb4 -N -B
  else
    printf '%s\n' "$sql" | MYSQL_PWD="$ADMIN_PASS" mysql --host="$DB_HOST_VAL" --port="$DB_PORT_VAL" --user="$ADMIN_USER" --default-character-set=utf8mb4 -N -B
  fi
}

grant_verify_schema_if_needed() {
  local target_schema="$1"
  [[ -n "$DB_USER_VAL" && "$DB_USER_VAL" != "$ADMIN_USER" && "$DB_USER_VAL" != "root" ]] || return 0
  local escaped_user="${DB_USER_VAL//\'/\'\'}"
  local grantees
  grantees="$(run_mysql_sql "SELECT CONCAT('''', REPLACE(User, '''', ''''''), '''@''', REPLACE(Host, '''', ''''''), '''') FROM mysql.user WHERE User='${escaped_user}' ORDER BY Host;" || true)"
  [[ -n "$grantees" ]] || return 0
  while IFS= read -r grantee; do
    [[ -n "$grantee" ]] || continue
    run_mysql_sql "GRANT ALL PRIVILEGES ON \`${target_schema}\`.* TO ${grantee};"
  done <<< "$grantees"
}

if [[ "$EPHEMERAL_CONTAINER" -eq 1 ]]; then
  run_mysql_sql "CREATE TABLE \`${SOURCE_DB}\`.drill_check (id INT PRIMARY KEY AUTO_INCREMENT, marker VARCHAR(64) NOT NULL); INSERT INTO \`${SOURCE_DB}\`.drill_check (marker) VALUES ('apex-pitr-ok-1'),('apex-pitr-ok-2');"
elif [[ "$LOCAL_MYSQL" -eq 1 ]]; then
  EXISTING_DRILL="$(run_mysql_sql "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name IN ('${SOURCE_DB}','${VERIFY_SCHEMA}');")"
  if [[ "$EXISTING_DRILL" -gt 0 ]]; then
    echo "Schema de drill '${SOURCE_DB}' ou '${VERIFY_SCHEMA}' ja existe no MySQL local. Abortando por seguranca." >&2
    exit 1
  fi
  echo "[0/5] Criando e semeando schema isolado de origem '${SOURCE_DB}' no MySQL 8.4 local..."
  run_mysql_sql "CREATE DATABASE \`${SOURCE_DB}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
  DROP_SOURCE_SCHEMA=1
  grant_verify_schema_if_needed "$SOURCE_DB"
  run_mysql_sql "USE \`${SOURCE_DB}\`;
CREATE TABLE drill_clientes (
  id INT PRIMARY KEY AUTO_INCREMENT,
  nome VARCHAR(80) NOT NULL,
  criado_em DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;
CREATE TABLE drill_vendas (
  id INT PRIMARY KEY AUTO_INCREMENT,
  cliente_id INT NOT NULL,
  valor_total DECIMAL(12,2) NOT NULL,
  status VARCHAR(24) NOT NULL,
  CONSTRAINT fk_drill_vendas_cliente FOREIGN KEY (cliente_id) REFERENCES drill_clientes(id)
) ENGINE=InnoDB;
INSERT INTO drill_clientes (nome) VALUES ('Cliente Drill Alpha'), ('Cliente Drill Beta');
INSERT INTO drill_vendas (cliente_id, valor_total, status) VALUES (1, 149.90, 'CONCLUIDA'), (2, 89.50, 'CONCLUIDA'), (1, 25.00, 'ABERTA');"
fi

echo "[1/5] Executando backup criptografado (gzip + AES-256-GCM + SHA-256 + manifest) de '${SOURCE_DB}'..."
BACKUP_ARGS=(--output-dir "$WORK_DIR" --mode "$MODE" --database "$SOURCE_DB")
[[ -n "$ENV_FILE" ]] && BACKUP_ARGS+=(--env-file "$ENV_FILE")
[[ -n "$CONTAINER_NAME" ]] && BACKUP_ARGS+=(--container "$CONTAINER_NAME")
[[ -n "$TARGET_HOST" ]] && BACKUP_ARGS+=(--host "$TARGET_HOST")
[[ -n "$TARGET_PORT" ]] && BACKUP_ARGS+=(--port "$TARGET_PORT")
bash "${SCRIPT_DIR}/backup-mysql.sh" "${BACKUP_ARGS[@]}"

ENC_FILE="$(find "$WORK_DIR" -maxdepth 1 -type f -name "apex-${SOURCE_DB}-*.sql.gz.enc" | sort | tail -n 1)"
[[ -n "$ENC_FILE" && -f "${ENC_FILE}.sha256" && -f "${ENC_FILE}.manifest.json" ]] || { echo "Artefato .sql.gz.enc, .sha256 ou .manifest.json nao gerado." >&2; exit 1; }

if command -v sha256sum >/dev/null 2>&1; then
  ACTUAL_SHA="$(sha256sum "$ENC_FILE" | awk '{print tolower($1)}')"
else
  ACTUAL_SHA="$(shasum -a 256 "$ENC_FILE" | awk '{print tolower($1)}')"
fi
RECORDED_SHA="$(awk '{print tolower($1)}' "${ENC_FILE}.sha256" | head -n 1)"
[[ "$ACTUAL_SHA" == "$RECORDED_SHA" ]] || { echo "Divergencia SHA-256 no sidecar: esperado=${RECORDED_SHA} obtido=${ACTUAL_SHA}" >&2; exit 1; }
node -e '
  const fs = require("node:fs");
  const path = require("node:path");
  const m = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
  if (m.file !== path.basename(process.argv[2]) || m.database !== process.argv[3] || m.sha256 !== process.argv[4] || !m.encrypted || !m.compressed) {
    console.error("Manifesto inconsistente:", m);
    process.exit(1);
  }
' "${ENC_FILE}.manifest.json" "$ENC_FILE" "$SOURCE_DB" "$ACTUAL_SHA"

echo "[2/5] Criando schema isolado '${VERIFY_SCHEMA}'..."
run_mysql_sql "CREATE DATABASE IF NOT EXISTS \`${VERIFY_SCHEMA}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
DROP_VERIFY_SCHEMA=1
grant_verify_schema_if_needed "$VERIFY_SCHEMA"

echo "[3/5] Executando restore (SHA-256 + AES-256-GCM + gunzip) em '${VERIFY_SCHEMA}'..."
RESTORE_ARGS=(--file "$ENC_FILE" --allow-data-loss --confirm-db "$VERIFY_SCHEMA" --database "$VERIFY_SCHEMA" --mode "$MODE" --env test)
[[ -n "$ENV_FILE" ]] && RESTORE_ARGS+=(--env-file "$ENV_FILE")
[[ -n "$CONTAINER_NAME" ]] && RESTORE_ARGS+=(--container "$CONTAINER_NAME")
[[ -n "$TARGET_HOST" ]] && RESTORE_ARGS+=(--host "$TARGET_HOST")
[[ -n "$TARGET_PORT" ]] && RESTORE_ARGS+=(--port "$TARGET_PORT")
bash "${SCRIPT_DIR}/restore-mysql.sh" "${RESTORE_ARGS[@]}"

echo "[4/5] Verificando contagem exata de tabelas, linhas e integridade em '${VERIFY_SCHEMA}'..."
mapfile -t SRC_TABLE_NAMES < <(run_mysql_sql "SELECT table_name FROM information_schema.tables WHERE table_schema='${SOURCE_DB}' AND table_type='BASE TABLE' ORDER BY table_name;" | tr -d '\r')
mapfile -t DST_TABLE_NAMES < <(run_mysql_sql "SELECT table_name FROM information_schema.tables WHERE table_schema='${VERIFY_SCHEMA}' AND table_type='BASE TABLE' ORDER BY table_name;" | tr -d '\r')

SRC_TABLES="${#SRC_TABLE_NAMES[@]}"
DST_TABLES="${#DST_TABLE_NAMES[@]}"
if [[ "$DST_TABLES" -le 0 || "$DST_TABLES" -ne "$SRC_TABLES" ]]; then
  echo "Divergencia na contagem de tabelas: origem=${SRC_TABLES} vs restaurado=${DST_TABLES}" >&2
  exit 1
fi

TOTAL_ROWS=0
ROW_DETAILS=""
for tbl in "${SRC_TABLE_NAMES[@]}"; do
  [[ -n "$tbl" ]] || continue
  SRC_CNT="$(run_mysql_sql "SELECT COUNT(*) FROM \`${SOURCE_DB}\`.\`${tbl}\`;")"
  DST_CNT="$(run_mysql_sql "SELECT COUNT(*) FROM \`${VERIFY_SCHEMA}\`.\`${tbl}\`;")"
  if [[ "$SRC_CNT" -ne "$DST_CNT" ]]; then
    echo "Divergencia de linhas em '${tbl}': origem=${SRC_CNT} vs restaurado=${DST_CNT}" >&2
    exit 1
  fi
  TOTAL_ROWS=$((TOTAL_ROWS + DST_CNT))
  ROW_DETAILS="${ROW_DETAILS:+${ROW_DETAILS}, }${tbl}=${DST_CNT}"
done

FLYWAY_EXISTS="$(run_mysql_sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${VERIFY_SCHEMA}' AND table_name='flyway_schema_history';")"
if [[ "$FLYWAY_EXISTS" -gt 0 ]]; then
  FAILED_FLYWAY="$(run_mysql_sql "SELECT COUNT(*) FROM \`${VERIFY_SCHEMA}\`.flyway_schema_history WHERE success=0;")"
  [[ "$FAILED_FLYWAY" -eq 0 ]] || { echo "Migrations Flyway com falha encontradas: ${FAILED_FLYWAY}" >&2; exit 1; }
fi

if [[ "$EPHEMERAL_CONTAINER" -eq 1 ]]; then
  DRILL_ROWS="$(run_mysql_sql "SELECT COUNT(*) FROM \`${VERIFY_SCHEMA}\`.drill_check;")"
  [[ "$DRILL_ROWS" -eq 2 ]] || { echo "Esperado 2 registros em drill_check, obtido ${DRILL_ROWS}" >&2; exit 1; }
fi

echo "[5/5] DRILL PASS: origem=${SRC_TABLES} tabelas | restaurado=${DST_TABLES} tabelas | total_linhas=${TOTAL_ROWS} (${ROW_DETAILS}) | sha256=${ACTUAL_SHA} | arquivo=$(basename "$ENC_FILE")"
