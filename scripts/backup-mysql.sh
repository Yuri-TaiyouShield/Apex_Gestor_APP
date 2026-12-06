#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"

OUTPUT_DIR="./backups"
RETENTION_DAYS=0
PRUNE_EXPIRED=0
ENV_FILE=""
MODE="auto"
CONTAINER_NAME=""
TARGET_HOST=""
TARGET_PORT=""
DATABASE_NAME=""
NO_COMPRESS=0
WEBHOOK_URL=""

usage() {
  cat <<'EOF'
Uso: backup-mysql.sh [opcoes]
  --output-dir <dir>       Diretorio de destino (padrao: ./backups)
  --retention-days <N>     Dias de retencao quando --prune-expired estiver ativo
  --prune-expired          Remove backups expirados (opt-in)
  --env-file <arquivo>     Arquivo .env alternativo
  --mode <auto|native|container>
  --container <nome>       Nome do container MySQL (auto-detecta se omitido)
  --host <host>            Host MySQL alvo (modo native)
  --port <porta>           Porta MySQL alvo (modo native)
  --database <nome>        Nome do banco (sobrescreve DB_NAME)
  --no-compress            Nao comprime com gzip
  --webhook-url <url>      Webhook HTTP para alerta em caso de falha
  -h, --help               Exibe esta ajuda
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --output-dir) OUTPUT_DIR="$2"; shift 2 ;;
    --retention-days) RETENTION_DAYS="$2"; shift 2 ;;
    --prune-expired) PRUNE_EXPIRED=1; shift ;;
    --env-file) ENV_FILE="$2"; shift 2 ;;
    --mode) MODE="$2"; shift 2 ;;
    --container) CONTAINER_NAME="$2"; shift 2 ;;
    --host) TARGET_HOST="$2"; shift 2 ;;
    --port) TARGET_PORT="$2"; shift 2 ;;
    --database) DATABASE_NAME="$2"; shift 2 ;;
    --no-compress) NO_COMPRESS=1; shift ;;
    --webhook-url) WEBHOOK_URL="$2"; shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Opcao desconhecida: $1" >&2; usage >&2; exit 2 ;;
  esac
done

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
    if [[ -n "${!key:-}" ]]; then
      continue
    fi
    local val="${line#*=}"
    val="$(printf '%s' "$val" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
    if [[ "$val" =~ ^\"(.*)\"$ ]] || [[ "$val" =~ ^\'(.*)\'$ ]]; then
      val="${BASH_REMATCH[1]}"
    fi
    export "${key}=${val}"
  done < "$file"
}

RESOLVED_ENV_FILE="${ENV_FILE:-${REPO_ROOT}/.env}"
load_env_file "$RESOLVED_ENV_FILE"

EFFECTIVE_WEBHOOK="${WEBHOOK_URL:-${APEX_BACKUP_WEBHOOK_URL:-}}"
DB_NAME_EFFECTIVE="${DATABASE_NAME:-${DB_NAME:-}}"

send_failure_webhook() {
  local msg="$1"
  [[ -n "$EFFECTIVE_WEBHOOK" ]] || return 0
  if command -v curl >/dev/null 2>&1; then
    local ts host_name payload
    ts="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
    host_name="$(hostname 2>/dev/null || echo unknown)"
    if command -v node >/dev/null 2>&1; then
      payload="$(node -e 'console.log(JSON.stringify({event:"apex_mysql_backup_failed",status:"FAILED",database:process.argv[1],host:process.argv[2],timestamp:process.argv[3],error:process.argv[4]}))' "${DB_NAME_EFFECTIVE}" "${host_name}" "${ts}" "${msg}")"
    else
      payload="{\"event\":\"apex_mysql_backup_failed\",\"status\":\"FAILED\",\"database\":\"${DB_NAME_EFFECTIVE}\",\"timestamp\":\"${ts}\"}"
    fi
    curl -fsS -m 10 -H "Content-Type: application/json" -d "$payload" "$EFFECTIVE_WEBHOOK" >/dev/null 2>&1 || true
  fi
}

fail_with_alert() {
  local msg="$1"
  echo "ERRO: ${msg}" >&2
  send_failure_webhook "$msg"
  exit 1
}

container_running() {
  local name="$1"
  [[ -n "$name" ]] || return 1
  command -v docker >/dev/null 2>&1 || return 1
  [[ "$(docker inspect -f '{{.State.Running}}' "$name" 2>/dev/null || true)" == "true" ]]
}

resolve_db_container_auto() {
  if [[ -n "$CONTAINER_NAME" ]]; then
    printf '%s' "$CONTAINER_NAME"
    return 0
  fi
  if command -v docker >/dev/null 2>&1; then
    local discovered
    discovered="$(docker ps --filter "label=com.docker.compose.service=apex-db" --filter "status=running" --format '{{.Names}}' 2>/dev/null | head -n 1 || true)"
    if [[ -n "$discovered" ]]; then
      printf '%s' "$discovered"
      return 0
    fi
  fi
  local c
  for c in apex-gestor-prod-apex-db-1 apex-gestor-banco-de-dados apex-gestor-dev-apex-db-1 apex-gestor-test-apex-db-1 apex-gestor-db; do
    if container_running "$c"; then
      printf '%s' "$c"
      return 0
    fi
  done
  printf '%s' "apex-gestor-db"
}

compute_sha256() {
  local target="$1"
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$target" | awk '{print tolower($1)}'
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$target" | awk '{print tolower($1)}'
  else
    fail_with_alert "Nenhum utilitario sha256sum/shasum encontrado."
  fi
}

encrypt_aes_gcm() {
  local in_file="$1"
  local out_file="$2"
  local passphrase="$3"
  command -v node >/dev/null 2>&1 || fail_with_alert "Node.js 20+ e obrigatorio para criptografia AES-256-GCM (APEXGCM1)."
  APEX_BACKUP_KEY_TMP="$passphrase" node -e '
const crypto = require("node:crypto");
const fs = require("node:fs");
const [inFile, outFile] = process.argv.slice(1);
const keyStr = process.env.APEX_BACKUP_KEY_TMP || "";
if (!keyStr || keyStr.length < 16) {
  console.error("APEX_BACKUP_ENCRYPTION_KEY deve ter ao menos 16 caracteres.");
  process.exit(1);
}
const magic = Buffer.from("APEXGCM1", "ascii");
const salt = crypto.randomBytes(16);
const iv = crypto.randomBytes(12);
const key = crypto.pbkdf2Sync(keyStr, salt, 200000, 32, "sha256");
const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
const outFd = fs.openSync(outFile, "w+", 0o600);
try {
  fs.writeSync(outFd, magic);
  fs.writeSync(outFd, salt);
  fs.writeSync(outFd, iv);
  const tagOffset = magic.length + salt.length + iv.length;
  fs.writeSync(outFd, Buffer.alloc(16));
  const inFd = fs.openSync(inFile, "r");
  try {
    const buf = Buffer.allocUnsafe(65536);
    let bytesRead;
    while ((bytesRead = fs.readSync(inFd, buf, 0, buf.length, null)) > 0) {
      const enc = cipher.update(buf.subarray(0, bytesRead));
      if (enc.length > 0) fs.writeSync(outFd, enc);
    }
    const finalChunk = cipher.final();
    if (finalChunk.length > 0) fs.writeSync(outFd, finalChunk);
    const tag = cipher.getAuthTag();
    fs.writeSync(outFd, tag, 0, tag.length, tagOffset);
  } finally {
    fs.closeSync(inFd);
  }
} finally {
  fs.closeSync(outFd);
}
' "$in_file" "$out_file" || fail_with_alert "Falha na criptografia AES-256-GCM."
}

DB_HOST_VAL="${TARGET_HOST:-${DB_HOST:-127.0.0.1}}"
DB_PORT_VAL="${TARGET_PORT:-${DB_PORT:-3306}}"
[[ "$DB_PORT_VAL" =~ ^[0-9]+$ ]] || fail_with_alert "Valor invalido para DB_PORT: ${DB_PORT_VAL}"

DB_USERNAME_VAL="${DB_USERNAME:-${DB_USER:-}}"
DB_PASSWORD_VAL="${DB_PASSWORD:-}"
[[ -n "$DB_NAME_EFFECTIVE" ]] || fail_with_alert "Variavel obrigatoria ausente: DB_NAME"
[[ -n "$DB_USERNAME_VAL" ]] || fail_with_alert "Variavel obrigatoria ausente: DB_USERNAME"
[[ -n "$DB_PASSWORD_VAL" ]] || fail_with_alert "Variavel obrigatoria ausente: DB_PASSWORD"

RESOLVED_CONTAINER="$(resolve_db_container_auto)"
HAS_NATIVE_DUMP=0
command -v mysqldump >/dev/null 2>&1 && HAS_NATIVE_DUMP=1

EFFECTIVE_MODE="$MODE"
if [[ "$EFFECTIVE_MODE" == "auto" ]]; then
  if [[ -z "$TARGET_HOST" && -z "$TARGET_PORT" && "${DB_MODE:-}" == "container" ]]; then
    container_running "$RESOLVED_CONTAINER" || fail_with_alert "DB_MODE=container configurada, mas container '${RESOLVED_CONTAINER}' nao esta em execucao."
    EFFECTIVE_MODE="container"
  elif [[ "$HAS_NATIVE_DUMP" -eq 1 ]]; then
    EFFECTIVE_MODE="native"
  elif container_running "$RESOLVED_CONTAINER"; then
    EFFECTIVE_MODE="container"
  else
    fail_with_alert "Nem 'mysqldump' nativo nem container '${RESOLVED_CONTAINER}' disponiveis."
  fi
fi

[[ "$EFFECTIVE_MODE" == "native" && "$HAS_NATIVE_DUMP" -ne 1 ]] && fail_with_alert "Modo native selecionado, mas 'mysqldump' nao encontrado."
[[ "$EFFECTIVE_MODE" == "container" ]] && { container_running "$RESOLVED_CONTAINER" || fail_with_alert "Container '${RESOLVED_CONTAINER}' nao esta em execucao."; }

mkdir -p "$OUTPUT_DIR"
TIMESTAMP="$(date +%Y%m%d-%H%M%S)"
RAW_SQL_FILE="${OUTPUT_DIR%/}/apex-${DB_NAME_EFFECTIVE}-${TIMESTAMP}.sql"

EFFECTIVE_USER="$DB_USERNAME_VAL"
EFFECTIVE_PASS="$DB_PASSWORD_VAL"
if [[ -n "${BACKUP_DB_USERNAME:-}" && -n "${BACKUP_DB_PASSWORD:-}" ]]; then
  EFFECTIVE_USER="$BACKUP_DB_USERNAME"
  EFFECTIVE_PASS="$BACKUP_DB_PASSWORD"
elif [[ "$EFFECTIVE_MODE" == "container" ]]; then
  if [[ -n "${MYSQL_ROOT_PASSWORD:-}" ]]; then
    EFFECTIVE_USER="root"
    EFFECTIVE_PASS="$MYSQL_ROOT_PASSWORD"
  elif [[ -n "${CONTAINER_DB_USERNAME:-}" ]]; then
    EFFECTIVE_USER="$CONTAINER_DB_USERNAME"
  elif [[ "$EFFECTIVE_USER" == "root" ]]; then
    EFFECTIVE_USER="apex_app"
  fi
fi

run_dump() {
  local include_pitr="$1"
  local common_args=(
    "--single-transaction"
    "--routines"
    "--triggers"
    "--events"
    "--hex-blob"
    "--default-character-set=utf8mb4"
    "--set-gtid-purged=OFF"
  )
  if [[ "$include_pitr" == "1" ]]; then
    common_args+=("--source-data=2" "--flush-logs")
  fi
  common_args+=("--user=${EFFECTIVE_USER}")

  local err_log
  err_log="$(mktemp)"
  local rc=0
  if [[ "$EFFECTIVE_MODE" == "native" ]]; then
    MYSQL_PWD="$EFFECTIVE_PASS" mysqldump --host="$DB_HOST_VAL" --port="$DB_PORT_VAL" "${common_args[@]}" --result-file="$RAW_SQL_FILE" "$DB_NAME_EFFECTIVE" 2>"$err_log" || rc=$?
  else
    MYSQL_PWD="$EFFECTIVE_PASS" docker exec -i -e MYSQL_PWD "$RESOLVED_CONTAINER" mysqldump --host=127.0.0.1 --port=3306 "${common_args[@]}" "$DB_NAME_EFFECTIVE" >"$RAW_SQL_FILE" 2>"$err_log" || rc=$?
  fi
  DUMP_ERR_TEXT="$(cat "$err_log" 2>/dev/null || true)"
  rm -f "$err_log"
  return "$rc"
}

PITR_INCLUDED=1
if ! run_dump 1; then
  if grep -Eqi 'RELOAD|FLUSH_TABLES|BINLOG_ADMIN|REPLICATION CLIENT|Access denied' <<<"$DUMP_ERR_TEXT"; then
    echo "AVISO: Usuario '${EFFECTIVE_USER}' sem privilegio RELOAD/REPLICATION CLIENT; executando fallback sem coordenada binlog PITR." >&2
    PITR_INCLUDED=0
    run_dump 0 || { rm -f "$RAW_SQL_FILE"; fail_with_alert "mysqldump falhou: ${DUMP_ERR_TEXT}"; }
  else
    rm -f "$RAW_SQL_FILE"
    fail_with_alert "mysqldump falhou: ${DUMP_ERR_TEXT}"
  fi
fi

[[ -s "$RAW_SQL_FILE" ]] || { rm -f "$RAW_SQL_FILE"; fail_with_alert "Backup vazio: ${RAW_SQL_FILE}"; }
if ! head -c 8192 "$RAW_SQL_FILE" | grep -Eqi 'MySQL dump|mysqldump|CREATE[[:space:]]+TABLE|SET[[:space:]]+@|/\*!|INSERT[[:space:]]+INTO|DROP[[:space:]]+TABLE'; then
  rm -f "$RAW_SQL_FILE"
  fail_with_alert "Arquivo de backup gerado nao possui cabecalho SQL valido."
fi

BINLOG_LINE="$(head -c 8192 "$RAW_SQL_FILE" | grep -Eo "(SOURCE_LOG_FILE|MASTER_LOG_FILE)='[^']+',[[:space:]]*(SOURCE_LOG_POS|MASTER_LOG_POS)=[0-9]+" | head -n 1 || true)"
BINLOG_FILE=""
BINLOG_POS=""
if [[ "$BINLOG_LINE" =~ LOG_FILE=\'([^\']+)\'.*LOG_POS=([0-9]+) ]]; then
  BINLOG_FILE="${BASH_REMATCH[1]}"
  BINLOG_POS="${BASH_REMATCH[2]}"
fi

FINAL_FILE="$RAW_SQL_FILE"
COMPRESSED_BOOL=false
if [[ "$NO_COMPRESS" -eq 0 ]]; then
  gzip -c "$RAW_SQL_FILE" > "${RAW_SQL_FILE}.gz"
  rm -f "$RAW_SQL_FILE"
  FINAL_FILE="${RAW_SQL_FILE}.gz"
  COMPRESSED_BOOL=true
fi

ENCRYPTED_BOOL=false
if [[ -n "${APEX_BACKUP_ENCRYPTION_KEY:-}" ]]; then
  encrypt_aes_gcm "$FINAL_FILE" "${FINAL_FILE}.enc" "$APEX_BACKUP_ENCRYPTION_KEY"
  rm -f "$FINAL_FILE"
  FINAL_FILE="${FINAL_FILE}.enc"
  ENCRYPTED_BOOL=true
fi

FINAL_NAME="$(basename "$FINAL_FILE")"
FINAL_SIZE="$(wc -c < "$FINAL_FILE" | tr -d '[:space:]')"
CHECKSUM="$(compute_sha256 "$FINAL_FILE")"
SHA_FILE="${FINAL_FILE}.sha256"
printf '%s *%s\n' "$CHECKSUM" "$FINAL_NAME" > "$SHA_FILE"

MANIFEST_FILE="${FINAL_FILE}.manifest.json"
CREATED_UTC="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
BINLOG_POS_JSON="null"
if [[ -n "$BINLOG_POS" && "$BINLOG_POS" =~ ^[0-9]+$ ]]; then
  BINLOG_POS_JSON="$BINLOG_POS"
fi
cat > "$MANIFEST_FILE" <<EOF
{
  "file": "${FINAL_NAME}",
  "sizeBytes": ${FINAL_SIZE},
  "sha256": "${CHECKSUM}",
  "database": "${DB_NAME_EFFECTIVE}",
  "mode": "${EFFECTIVE_MODE}",
  "compressed": ${COMPRESSED_BOOL},
  "encrypted": ${ENCRYPTED_BOOL},
  "pitrBinlog": $( [[ "$PITR_INCLUDED" -eq 1 ]] && echo true || echo false ),
  "binlogFile": "${BINLOG_FILE}",
  "binlogPos": "${BINLOG_POS}",
  "binlogPosition": ${BINLOG_POS_JSON},
  "createdAtUtc": "${CREATED_UTC}"
}
EOF

if [[ -n "${APEX_BACKUP_S3_URI:-}" ]]; then
  S3_BASE="${APEX_BACKUP_S3_URI%/}"
  if command -v aws >/dev/null 2>&1; then
    for artifact in "$FINAL_FILE" "$SHA_FILE" "$MANIFEST_FILE"; do
      if [[ -n "${APEX_BACKUP_S3_ENDPOINT:-}" ]]; then
        aws s3 cp "$artifact" "${S3_BASE}/$(basename "$artifact")" --endpoint-url "$APEX_BACKUP_S3_ENDPOINT" || fail_with_alert "Upload S3/R2 falhou."
      else
        aws s3 cp "$artifact" "${S3_BASE}/$(basename "$artifact")" || fail_with_alert "Upload S3/R2 falhou."
      fi
    done
    echo "Upload off-site S3/R2 concluido para: ${S3_BASE}"
  elif command -v rclone >/dev/null 2>&1; then
    for artifact in "$FINAL_FILE" "$SHA_FILE" "$MANIFEST_FILE"; do
      rclone copy "$artifact" "$S3_BASE" || fail_with_alert "Upload rclone falhou."
    done
    echo "Upload off-site rclone concluido para: ${S3_BASE}"
  else
    fail_with_alert "APEX_BACKUP_S3_URI configurado, mas nem 'aws' nem 'rclone' encontrados."
  fi
fi

if [[ "$PRUNE_EXPIRED" -eq 1 && "$RETENTION_DAYS" -gt 0 ]]; then
  find "$OUTPUT_DIR" -maxdepth 1 -type f -name 'apex-*.sql*' ! -name '*.sha256' ! -name '*.manifest.json' -mtime +"$RETENTION_DAYS" ! -samefile "$FINAL_FILE" -print0 | while IFS= read -r -d '' old_file; do
    rm -f "$old_file" "${old_file}.sha256" "${old_file}.manifest.json"
  done
fi

echo "Backup criado (${EFFECTIVE_MODE}): ${FINAL_FILE} (${FINAL_SIZE} bytes) [gzip=${COMPRESSED_BOOL}, aes256gcm=${ENCRYPTED_BOOL}, pitr=${PITR_INCLUDED}]"
[[ -n "$BINLOG_FILE" ]] && echo "Coordenada PITR: binlog=${BINLOG_FILE} pos=${BINLOG_POS}"
echo "SHA-256 gravado: ${SHA_FILE} (${CHECKSUM})"
echo "Manifest gravado: ${MANIFEST_FILE}"
