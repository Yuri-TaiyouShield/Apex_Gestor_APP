#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"

ENV_FILE=""
MODE="auto"
CONTAINER_NAME=""
SOURCE_DB=""
EPHEMERAL_CONTAINER=0
KEEP_ARTIFACTS=0

usage() {
  cat <<'EOF'
Uso: verify-backup-restore.sh [opcoes]
  --env-file <arquivo>      Arquivo .env alternativo
  --mode <auto|native|container>
  --container <nome>        Container MySQL alvo
  --database <nome>         Banco de origem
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
    --ephemeral-container) EPHEMERAL_CONTAINER=1; shift ;;
    --keep-artifacts) KEEP_ARTIFACTS=1; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Opcao desconhecida: $1" >&2; usage >&2; exit 2 ;;
  esac
done

STAMP="$(date +%Y%m%d%H%M%S)"
WORK_DIR="$(mktemp -d "/tmp/apex-backup-drill-${STAMP}.XXXXXX")"
VERIFY_SCHEMA="apex_restore_verify_${STAMP}"
CREATED_CONTAINER=""
DROP_VERIFY_SCHEMA=0

# Chave efemera apenas para o drill de backup/restore criptografado
export APEX_BACKUP_ENCRYPTION_KEY="$(node -e 'console.log(require("node:crypto").randomBytes(24).toString("hex"))')"

cleanup() {
  if [[ "$DROP_VERIFY_SCHEMA" -eq 1 ]]; then
    run_mysql_sql "DROP DATABASE IF EXISTS \`${VERIFY_SCHEMA}\`;" >/dev/null 2>&1 || true
  fi
  if [[ -n "$CREATED_CONTAINER" ]]; then
    docker rm -f "$CREATED_CONTAINER" >/dev/null 2>&1 || true
  fi
  if [[ "$KEEP_ARTIFACTS" -eq 0 ]]; then
    rm -rf "$WORK_DIR"
  fi
}
trap cleanup EXIT

if [[ -n "$ENV_FILE" && -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
elif [[ -f "${REPO_ROOT}/.env" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "${REPO_ROOT}/.env"
  set +a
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

SOURCE_DB="${SOURCE_DB:-${DB_NAME:-apex_db}}"
DB_HOST_VAL="${DB_HOST:-127.0.0.1}"
DB_PORT_VAL="${DB_PORT:-3306}"
DB_USER_VAL="${DB_USERNAME:-apex_app}"
DB_PASS_VAL="${DB_PASSWORD:-}"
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
    echo "Nenhum MySQL nativo ou container em execucao encontrado (use --ephemeral-container para drill isolado)." >&2
    exit 1
  fi
fi

if [[ "$MODE" == "container" && -n "${MYSQL_ROOT_PASSWORD:-}" ]]; then
  ADMIN_USER="root"
  ADMIN_PASS="$MYSQL_ROOT_PASSWORD"
fi

run_mysql_sql() {
  local sql="$1"
  if [[ "$MODE" == "container" ]]; then
    MYSQL_PWD="$ADMIN_PASS" docker exec -i -e MYSQL_PWD "$CONTAINER_NAME" mysql --host=127.0.0.1 --port=3306 --user="$ADMIN_USER" -N -B -e "$sql"
  else
    MYSQL_PWD="$ADMIN_PASS" mysql --host="$DB_HOST_VAL" --port="$DB_PORT_VAL" --user="$ADMIN_USER" -N -B -e "$sql"
  fi
}

if [[ "$EPHEMERAL_CONTAINER" -eq 1 ]]; then
  run_mysql_sql "CREATE TABLE \`${SOURCE_DB}\`.drill_check (id INT PRIMARY KEY AUTO_INCREMENT, marker VARCHAR(64) NOT NULL); INSERT INTO \`${SOURCE_DB}\`.drill_check (marker) VALUES ('apex-pitr-ok-1'),('apex-pitr-ok-2');"
fi

echo "[1/5] Executando backup criptografado (gzip + AES-256-GCM + SHA-256) de '${SOURCE_DB}'..."
BACKUP_ARGS=(--output-dir "$WORK_DIR" --mode "$MODE" --database "$SOURCE_DB")
[[ -n "$ENV_FILE" ]] && BACKUP_ARGS+=(--env-file "$ENV_FILE")
[[ -n "$CONTAINER_NAME" ]] && BACKUP_ARGS+=(--container "$CONTAINER_NAME")
"${SCRIPT_DIR}/backup-mysql.sh" "${BACKUP_ARGS[@]}"

ENC_FILE="$(find "$WORK_DIR" -maxdepth 1 -type f -name "apex-${SOURCE_DB}-*.sql.gz.enc" | sort | tail -n 1)"
[[ -n "$ENC_FILE" && -f "${ENC_FILE}.sha256" ]] || { echo "Artefato .sql.gz.enc ou .sha256 nao gerado." >&2; exit 1; }

echo "[2/5] Criando schema isolado '${VERIFY_SCHEMA}'..."
run_mysql_sql "CREATE DATABASE IF NOT EXISTS \`${VERIFY_SCHEMA}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; GRANT ALL PRIVILEGES ON \`${VERIFY_SCHEMA}\`.* TO '${DB_USER_VAL}'@'%';"
DROP_VERIFY_SCHEMA=1

echo "[3/5] Executando restore (SHA-256 + AES-256-GCM + gunzip) em '${VERIFY_SCHEMA}'..."
RESTORE_ARGS=(--file "$ENC_FILE" --allow-data-loss --confirm-db "$VERIFY_SCHEMA" --database "$VERIFY_SCHEMA" --mode "$MODE" --env test)
[[ -n "$ENV_FILE" ]] && RESTORE_ARGS+=(--env-file "$ENV_FILE")
[[ -n "$CONTAINER_NAME" ]] && RESTORE_ARGS+=(--container "$CONTAINER_NAME")
"${SCRIPT_DIR}/restore-mysql.sh" "${RESTORE_ARGS[@]}"

echo "[4/5] Verificando contagem de tabelas e integridade em '${VERIFY_SCHEMA}'..."
SRC_TABLES="$(run_mysql_sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${SOURCE_DB}' AND table_type='BASE TABLE';")"
DST_TABLES="$(run_mysql_sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${VERIFY_SCHEMA}' AND table_type='BASE TABLE';")"

if [[ "$DST_TABLES" -le 0 || "$DST_TABLES" -ne "$SRC_TABLES" ]]; then
  echo "Divergencia na contagem de tabelas: origem=${SRC_TABLES} vs restaurado=${DST_TABLES}" >&2
  exit 1
fi

FLYWAY_EXISTS="$(run_mysql_sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='${VERIFY_SCHEMA}' AND table_name='flyway_schema_history';")"
if [[ "$FLYWAY_EXISTS" -gt 0 ]]; then
  FAILED_FLYWAY="$(run_mysql_sql "SELECT COUNT(*) FROM \`${VERIFY_SCHEMA}\`.flyway_schema_history WHERE success=0;")"
  [[ "$FAILED_FLYWAY" -eq 0 ]] || { echo "Migrations Flyway com falha encontradas: ${FAILED_FLYWAY}" >&2; exit 1; }
fi

if [[ "$EPHEMERAL_CONTAINER" -eq 1 ]]; then
  DRILL_ROWS="$(run_mysql_sql "SELECT COUNT(*) FROM \`${VERIFY_SCHEMA}\`.drill_check;")"
  [[ "$DRILL_ROWS" -eq 2 ]] || { echo "Esperado 2 registros em drill_check, obtido ${DRILL_ROWS}" >&2; exit 1; }
fi

echo "[5/5] DRILL PASS: origem=${SRC_TABLES} tabelas | restaurado=${DST_TABLES} tabelas | arquivo=$(basename "$ENC_FILE")"
