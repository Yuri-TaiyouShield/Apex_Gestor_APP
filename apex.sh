#!/usr/bin/env sh
set -eu

SCRIPT_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"

if ! command -v node >/dev/null 2>&1; then
  echo "Erro: Node.js 20+ nao encontrado no PATH." >&2
  exit 1
fi

NODE_MAJOR="$(node -p "process.versions.node.split('.')[0]")"
if [ "$NODE_MAJOR" -lt 20 ] 2>/dev/null; then
  echo "Erro: Node.js 20+ e obrigatorio (encontrado: $(node -v))." >&2
  exit 1
fi

CLI_PATH="$SCRIPT_DIR/scripts/infra/apex-cli.mjs"
if [ ! -f "$CLI_PATH" ]; then
  echo "Erro: CLI nao encontrada em $CLI_PATH" >&2
  exit 1
fi

if [ "$#" -gt 0 ]; then
  exec node "$CLI_PATH" "$@"
else
  exec node "$CLI_PATH" --help
fi
