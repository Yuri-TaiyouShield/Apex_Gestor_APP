#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"

BACKUP_FILE=""
ALLOW_DATA_LOSS=0
CONFIRM_DB=""
ENV_FILE=""
MODE="auto"
CONTAINER_NAME=""
ENVIRONMENT=""
TARGET_HOST=""
TARGET_PORT=""
DATABASE_NAME=""
PITR_STOP_DATETIME=""
BINLOG_DIR=""
MANIFEST_FILE=""
SKIP_GTIDS=0

usage() {
  cat <<'EOF'
Uso: restore-mysql.sh --file <arquivo> --confirm-db <banco> --allow-data-loss [opcoes]
  --file | --sql-file <arq>   Backup (.sql, .sql.gz, .sql.enc, .sql.gz.enc)
  --allow-data-loss           Confirmacao obrigatoria de sobrescrita
  --confirm-db <nome>         Nome exato do banco alvo
  --env <ambiente>            Ambiente (bloqueia prod/production)
  --env-file <arquivo>        Arquivo .env alternativo
  --mode <auto|native|container>
  --container <nome>          Container MySQL (auto-detecta se omitido)
  --host <host>               Host MySQL alvo (modo native)
  --port <porta>              Porta MySQL alvo (modo native)
  --database <nome>           Banco alvo (sobrescreve DB_NAME)
  --stop-datetime <ts>        Aplica PITR via mysqlbinlog ate 'YYYY-MM-DD HH:MM:SS'
  --binlog-dir <dir>          Diretorio com mysql-bin.* para PITR
  --manifest <arq>            Manifesto JSON alternativo (.manifest.json)
  --skip-gtids                Forca --skip-gtids no mysqlbinlog
  -h, --help                  Exibe esta ajuda
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --file|--sql-file) BACKUP_FILE="$2"; shift 2 ;;
    --allow-data-loss) ALLOW_DATA_LOSS=1; shift ;;
    --confirm-db) CONFIRM_DB="$2"; shift 2 ;;
    --env) ENVIRONMENT="$2"; shift 2 ;;
    --env-file) ENV_FILE="$2"; shift 2 ;;
    --mode) MODE="$2"; shift 2 ;;
    --container) CONTAINER_NAME="$2"; shift 2 ;;
    --host) TARGET_HOST="$2"; shift 2 ;;
    --port) TARGET_PORT="$2"; shift 2 ;;
    --database) DATABASE_NAME="$2"; shift 2 ;;
    --stop-datetime) PITR_STOP_DATETIME="$2"; shift 2 ;;
    --binlog-dir) BINLOG_DIR="$2"; shift 2 ;;
    --manifest) MANIFEST_FILE="$2"; shift 2 ;;
    --skip-gtids) SKIP_GTIDS=1; shift ;;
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
    [[ -n "${!key:-}" ]] && continue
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

for candidate in "$ENVIRONMENT" "${SPRING_PROFILES_ACTIVE:-}" "${APEX_ENV:-}" "${APP_ENV:-}"; do
  [[ -n "$candidate" ]] || continue
  for token in $(printf '%s' "$candidate" | tr ',;' ' '); do
    norm="$(printf '%s' "$token" | tr '[:upper:]' '[:lower:]')"
    if [[ "$norm" == "prod" || "$norm" == "production" ]]; then
      echo "BLOQUEADO: restore automatico em ambiente de producao ('${token}') e proibido por seguranca." >&2
      exit 2
    fi
  done
done

[[ "$ALLOW_DATA_LOSS" -eq 1 ]] || { echo "Restore sobrescreve dados. Reexecute com --allow-data-loss." >&2; exit 2; }
[[ -n "$BACKUP_FILE" && -f "$BACKUP_FILE" && -s "$BACKUP_FILE" ]] || { echo "Arquivo de backup ausente ou vazio: ${BACKUP_FILE}" >&2; exit 1; }

SHA_FILE="${BACKUP_FILE}.sha256"
[[ -f "$SHA_FILE" ]] || { echo "Arquivo SHA-256 obrigatorio ausente: ${SHA_FILE}" >&2; exit 1; }

EXPECTED_HASH="$(awk '{print tolower($1)}' "$SHA_FILE" | head -n 1)"
[[ "$EXPECTED_HASH" =~ ^[a-f0-9]{64}$ ]] || { echo "Formato SHA-256 invalido em ${SHA_FILE}" >&2; exit 1; }

if command -v sha256sum >/dev/null 2>&1; then
  ACTUAL_HASH="$(sha256sum "$BACKUP_FILE" | awk '{print tolower($1)}')"
elif command -v shasum >/dev/null 2>&1; then
  ACTUAL_HASH="$(shasum -a 256 "$BACKUP_FILE" | awk '{print tolower($1)}')"
else
  echo "Utilitario sha256sum/shasum nao encontrado." >&2
  exit 1
fi

[[ "$ACTUAL_HASH" == "$EXPECTED_HASH" ]] || { echo "Checksum SHA-256 divergente. Esperado=${EXPECTED_HASH} Obtido=${ACTUAL_HASH}" >&2; exit 1; }

TMP_FILES=()
cleanup() {
  local f
  for f in "${TMP_FILES[@]:-}"; do
    [[ -n "$f" ]] && rm -f "$f"
  done
}
trap cleanup EXIT

WORKING_FILE="$BACKUP_FILE"

MAGIC_HEAD="$(head -c 8 "$WORKING_FILE" 2>/dev/null || true)"
if [[ "$MAGIC_HEAD" == "APEXGCM1" || "$WORKING_FILE" == *.enc ]]; then
  [[ -n "${APEX_BACKUP_ENCRYPTION_KEY:-}" ]] || { echo "Backup criptografado, mas APEX_BACKUP_ENCRYPTION_KEY nao definida." >&2; exit 1; }
  command -v node >/dev/null 2>&1 || { echo "Node.js 20+ obrigatorio para descriptografar backup AES-256-GCM." >&2; exit 1; }
  DEC_TMP="$(mktemp)"
  TMP_FILES+=("$DEC_TMP")
  APEX_BACKUP_KEY_TMP="$APEX_BACKUP_ENCRYPTION_KEY" node -e '
const crypto = require("node:crypto");
const fs = require("node:fs");
const [inFile, outFile] = process.argv.slice(1);
const keyStr = process.env.APEX_BACKUP_KEY_TMP || "";
const stat = fs.statSync(inFile);
if (stat.size < 52) process.exit(1);
const inFd = fs.openSync(inFile, "r");
try {
  const header = Buffer.alloc(52);
  fs.readSync(inFd, header, 0, 52, 0);
  if (header.subarray(0, 8).toString("ascii") !== "APEXGCM1") process.exit(1);
  const key = crypto.pbkdf2Sync(keyStr, header.subarray(8, 24), 200000, 32, "sha256");
  const decipher = crypto.createDecipheriv("aes-256-gcm", key, header.subarray(24, 36));
  decipher.setAuthTag(header.subarray(36, 52));
  const outFd = fs.openSync(outFile, "w", 0o600);
  try {
    const buf = Buffer.allocUnsafe(65536);
    let pos = 52;
    while (pos < stat.size) {
      const toRead = Math.min(buf.length, stat.size - pos);
      const n = fs.readSync(inFd, buf, 0, toRead, pos);
      if (n <= 0) break;
      pos += n;
      const dec = decipher.update(buf.subarray(0, n));
      if (dec.length > 0) fs.writeSync(outFd, dec);
    }
    const fin = decipher.final();
    if (fin.length > 0) fs.writeSync(outFd, fin);
  } finally {
    fs.closeSync(outFd);
  }
} finally {
  fs.closeSync(inFd);
}
' "$WORKING_FILE" "$DEC_TMP" || { echo "Descriptografia AES-256-GCM falhou (chave invalida ou arquivo adulterado)." >&2; exit 1; }
  WORKING_FILE="$DEC_TMP"
fi

if [[ "$BACKUP_FILE" == *.gz || "$BACKUP_FILE" == *.gz.enc ]] || gzip -t "$WORKING_FILE" >/dev/null 2>&1; then
  SQL_TMP="$(mktemp)"
  TMP_FILES+=("$SQL_TMP")
  gzip -dc "$WORKING_FILE" > "$SQL_TMP"
  WORKING_FILE="$SQL_TMP"
fi

if ! head -c 4096 "$WORKING_FILE" | grep -Eqi 'MySQL dump|mysqldump|CREATE[[:space:]]+|SET[[:space:]]+|/\*!|INSERT[[:space:]]+INTO|DROP[[:space:]]+TABLE|-- '; then
  echo "Integridade falhou: cabecalho do arquivo nao parece um dump SQL valido." >&2
  exit 1
fi

DB_HOST_VAL="${TARGET_HOST:-${DB_HOST:-127.0.0.1}}"
DB_PORT_VAL="${TARGET_PORT:-${DB_PORT:-3306}}"
DB_NAME_VAL="${DATABASE_NAME:-${DB_NAME:-}}"
DB_USERNAME_VAL="${DB_USERNAME:-${DB_USER:-}}"
DB_PASSWORD_VAL="${DB_PASSWORD:-}"

[[ -n "$DB_NAME_VAL" && -n "$DB_USERNAME_VAL" && -n "$DB_PASSWORD_VAL" ]] || { echo "DB_NAME, DB_USERNAME e DB_PASSWORD sao obrigatorios." >&2; exit 1; }
[[ "$CONFIRM_DB" == "$DB_NAME_VAL" ]] || { echo "Confirmacao --confirm-db '${CONFIRM_DB}' diverge do banco alvo '${DB_NAME_VAL}'." >&2; exit 2; }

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

RESOLVED_CONTAINER="$(resolve_db_container_auto)"
HAS_NATIVE_MYSQL=0
command -v mysql >/dev/null 2>&1 && HAS_NATIVE_MYSQL=1

EFFECTIVE_MODE="$MODE"
if [[ "$EFFECTIVE_MODE" == "auto" ]]; then
  if [[ -z "$TARGET_HOST" && -z "$TARGET_PORT" && "${DB_MODE:-}" == "container" ]]; then
    container_running "$RESOLVED_CONTAINER" || { echo "Container '${RESOLVED_CONTAINER}' nao esta em execucao." >&2; exit 1; }
    EFFECTIVE_MODE="container"
  elif [[ "$HAS_NATIVE_MYSQL" -eq 1 ]]; then
    EFFECTIVE_MODE="native"
  elif container_running "$RESOLVED_CONTAINER"; then
    EFFECTIVE_MODE="container"
  else
    echo "Nem 'mysql' nativo nem container '${RESOLVED_CONTAINER}' disponiveis." >&2
    exit 1
  fi
fi

EFFECTIVE_USER="$DB_USERNAME_VAL"
if [[ "$EFFECTIVE_MODE" == "container" ]]; then
  if [[ -n "${CONTAINER_DB_USERNAME:-}" ]]; then
    EFFECTIVE_USER="$CONTAINER_DB_USERNAME"
  elif [[ "$EFFECTIVE_USER" == "root" ]]; then
    EFFECTIVE_USER="apex_app"
  fi
fi

run_mysql_stream() {
  local sql_path="$1"
  if [[ "$EFFECTIVE_MODE" == "native" ]]; then
    MYSQL_PWD="$DB_PASSWORD_VAL" mysql --host="$DB_HOST_VAL" --port="$DB_PORT_VAL" --user="$EFFECTIVE_USER" --database="$DB_NAME_VAL" --binary-mode=1 --default-character-set=utf8mb4 < "$sql_path"
  else
    MYSQL_PWD="$DB_PASSWORD_VAL" docker exec -i -e MYSQL_PWD "$RESOLVED_CONTAINER" mysql --host=127.0.0.1 --port=3306 --user="$EFFECTIVE_USER" --database="$DB_NAME_VAL" --binary-mode=1 --default-character-set=utf8mb4 < "$sql_path"
  fi
}

run_mysql_stream "$WORKING_FILE"

if [[ -n "$PITR_STOP_DATETIME" ]]; then
  [[ -n "$BINLOG_DIR" && -d "$BINLOG_DIR" ]] || { echo "PITR exige --binlog-dir valido." >&2; exit 1; }
  command -v mysqlbinlog >/dev/null 2>&1 || { echo "Utilitario mysqlbinlog nao encontrado." >&2; exit 1; }
  RESOLVED_MANIFEST="${MANIFEST_FILE:-${BACKUP_FILE}.manifest.json}"
  [[ -f "$RESOLVED_MANIFEST" ]] || { echo "PITR exige manifesto com coordenadas de binlog: ${RESOLVED_MANIFEST}" >&2; exit 1; }

  START_BINLOG_FILE=""
  START_BINLOG_POS=""
  if command -v node >/dev/null 2>&1; then
    MANIFEST_COORDS="$(node -e '
      const fs = require("node:fs");
      const m = JSON.parse(fs.readFileSync(process.argv[1], "utf8"));
      const file = String(m.binlogFile || "").trim();
      const pos = String((m.binlogPosition !== undefined && m.binlogPosition !== null && String(m.binlogPosition).trim() !== "") ? m.binlogPosition : (m.binlogPos || "")).trim();
      console.log(file + "\n" + pos);
    ' "$RESOLVED_MANIFEST")"
    START_BINLOG_FILE="$(printf '%s\n' "$MANIFEST_COORDS" | sed -n '1p')"
    START_BINLOG_POS="$(printf '%s\n' "$MANIFEST_COORDS" | sed -n '2p')"
  else
    START_BINLOG_FILE="$(grep -Eo '"binlogFile"[[:space:]]*:[[:space:]]*"[^"]*"' "$RESOLVED_MANIFEST" | head -n 1 | sed -E 's/.*"([^"]*)"$/\1/' || true)"
    START_BINLOG_POS="$(grep -Eo '"binlogPosition"[[:space:]]*:[[:space:]]*"?[0-9]+"?' "$RESOLVED_MANIFEST" | head -n 1 | grep -Eo '[0-9]+' || true)"
    [[ -n "$START_BINLOG_POS" ]] || START_BINLOG_POS="$(grep -Eo '"binlogPos"[[:space:]]*:[[:space:]]*"?[0-9]+"?' "$RESOLVED_MANIFEST" | head -n 1 | grep -Eo '[0-9]+' || true)"
  fi

  [[ -n "$START_BINLOG_FILE" && "$START_BINLOG_POS" =~ ^[0-9]+$ && "$START_BINLOG_POS" -gt 0 ]] || {
    echo "Manifesto '${RESOLVED_MANIFEST}' sem coordenadas PITR validas (binlogFile='${START_BINLOG_FILE}', binlogPosition='${START_BINLOG_POS}')." >&2
    exit 1
  }

  if [[ ! "$START_BINLOG_FILE" =~ ^(.+)\.([0-9]+)$ ]]; then
    echo "Formato de arquivo binlog invalido no manifesto: '${START_BINLOG_FILE}'." >&2
    exit 1
  fi
  BINLOG_PREFIX="${BASH_REMATCH[1]}"
  START_SEQ=$((10#${BASH_REMATCH[2]}))

  mapfile -t ALL_BINLOGS < <(
    find "$BINLOG_DIR" -maxdepth 1 -type f -name "${BINLOG_PREFIX}.[0-9]*" ! -name '*.index' |
      while IFS= read -r p; do
        b="$(basename "$p")"
        if [[ "$b" =~ ^${BINLOG_PREFIX}\.([0-9]+)$ ]]; then
          printf '%012d\t%s\n' "$((10#${BASH_REMATCH[1]}))" "$p"
        fi
      done | sort -n | cut -f2-
  )
  [[ "${#ALL_BINLOGS[@]}" -gt 0 ]] || { echo "Nenhum ${BINLOG_PREFIX}.* encontrado em ${BINLOG_DIR}" >&2; exit 1; }

  FOUND_START=0
  BINLOGS=()
  for bpath in "${ALL_BINLOGS[@]}"; do
    bname="$(basename "$bpath")"
    if [[ "$bname" == "$START_BINLOG_FILE" ]]; then
      FOUND_START=1
    fi
    if [[ "$bname" =~ \.([0-9]+)$ ]]; then
      bseq=$((10#${BASH_REMATCH[1]}))
      if [[ "$bseq" -ge "$START_SEQ" ]]; then
        BINLOGS+=("$bpath")
      fi
    fi
  done

  [[ "$FOUND_START" -eq 1 && "${#BINLOGS[@]}" -gt 0 ]] || {
    echo "Binlog inicial '${START_BINLOG_FILE}' do manifesto nao encontrado em ${BINLOG_DIR}." >&2
    exit 1
  }

  if [[ "$SKIP_GTIDS" -eq 0 ]]; then
    GTID_MODE_VAL=""
    if [[ "$EFFECTIVE_MODE" == "native" ]]; then
      GTID_MODE_VAL="$(MYSQL_PWD="$DB_PASSWORD_VAL" mysql --host="$DB_HOST_VAL" --port="$DB_PORT_VAL" --user="$EFFECTIVE_USER" -N -B -e "SELECT @@GLOBAL.gtid_mode;" 2>/dev/null || true)"
    else
      GTID_MODE_VAL="$(MYSQL_PWD="$DB_PASSWORD_VAL" docker exec -i -e MYSQL_PWD "$RESOLVED_CONTAINER" mysql --host=127.0.0.1 --port=3306 --user="$EFFECTIVE_USER" -N -B -e "SELECT @@GLOBAL.gtid_mode;" 2>/dev/null || true)"
    fi
    if [[ "${GTID_MODE_VAL^^}" == ON* ]]; then
      SKIP_GTIDS=1
    fi
  fi

  PITR_SQL="$(mktemp)"
  TMP_FILES+=("$PITR_SQL")
  PITR_ARGS=(--database="$DB_NAME_VAL" --start-position="$START_BINLOG_POS" --stop-datetime="$PITR_STOP_DATETIME")
  [[ "$SKIP_GTIDS" -eq 1 ]] && PITR_ARGS+=(--skip-gtids)
  PITR_ARGS+=(--result-file="$PITR_SQL" "${BINLOGS[@]}")
  mysqlbinlog "${PITR_ARGS[@]}"
  run_mysql_stream "$PITR_SQL"
  echo "PITR aplicado via mysqlbinlog a partir de '${START_BINLOG_FILE}:${START_BINLOG_POS}' (skip-gtids=${SKIP_GTIDS}) ate '${PITR_STOP_DATETIME}'."
fi

echo "SHA-256 validado (${ACTUAL_HASH})."
echo "Restore aplicado (${EFFECTIVE_MODE}) em ${DB_HOST_VAL}:${DB_PORT_VAL}/${DB_NAME_VAL}."
