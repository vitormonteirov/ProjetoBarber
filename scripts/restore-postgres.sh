#!/usr/bin/env bash
set -euo pipefail
umask 077

# ==============================================================================
# Script de Restauração Controlada do PostgreSQL (Docker Compose / VPS)
# ATENÇÃO: Esta operação SOBRESCREVE os dados atuais do banco!
# Uso:
#   ./scripts/restore-postgres.sh /var/backups/projetobarber/barber_db_YYYYMMDD_HHMMSS.sql.gz
#   AGE_IDENTITY_FILE=/root/.config/age/key.txt ./scripts/restore-postgres.sh .../barber_db_....sql.gz.age
# ==============================================================================

if [[ $# -ne 1 ]]; then
  echo "Uso: $0 <caminho-do-arquivo-de-backup (.sql.gz ou .sql.gz.age)>" >&2
  exit 1
fi

BACKUP_FILE="$1"
if [[ ! -f "${BACKUP_FILE}" ]]; then
  echo "ERRO: Arquivo não encontrado: ${BACKUP_FILE}" >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ENV_FILE="${PROJECT_ROOT}/.env"

read_env_var() {
  local key="$1"
  local file="$2"
  if [[ -f "${file}" ]]; then
    grep -E "^${key}=" "${file}" | tail -n 1 | cut -d '=' -f 2- | tr -d '\r' | sed -E 's/^["'"'"'](.*)["'"'"']$/\1/' || true
  fi
}

DB_NAME="${POSTGRES_DB:-$(read_env_var POSTGRES_DB "${ENV_FILE}")}"
DB_NAME="${DB_NAME:-barber_db}"
DB_USER="${DB_USERNAME:-$(read_env_var DB_USERNAME "${ENV_FILE}")}"
DB_USER="${DB_USER:-barber_user}"

if [[ -f "${BACKUP_FILE}.sha256" ]]; then
  echo "[$(date -Iseconds)] Verificando integridade SHA-256..."
  sha256sum -c "${BACKUP_FILE}.sha256"
fi

if [[ "${FORCE_RESTORE:-false}" != "true" ]]; then
  echo "ATENÇÃO: Você está prestes a sobrescrever o banco '${DB_NAME}' com '${BACKUP_FILE}'."
  read -r -p "Digite 'RESTAURAR' para confirmar: " CONFIRM
  if [[ "${CONFIRM}" != "RESTAURAR" ]]; then
    echo "Operação cancelada."
    exit 1
  fi
fi

cd "${PROJECT_ROOT}"
echo "[$(date -Iseconds)] Iniciando restauração no banco '${DB_NAME}'..."

if [[ "${BACKUP_FILE}" == *.age ]]; then
  if [[ -z "${AGE_IDENTITY_FILE:-}" || ! -f "${AGE_IDENTITY_FILE}" ]]; then
    echo "ERRO: Defina AGE_IDENTITY_FILE apontando para a chave privada 'age'." >&2
    exit 1
  fi
  age -d -i "${AGE_IDENTITY_FILE}" "${BACKUP_FILE}" | gunzip -c | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "${DB_USER}" -d "${DB_NAME}"
else
  gzip -t "${BACKUP_FILE}"
  gunzip -c "${BACKUP_FILE}" | docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "${DB_USER}" -d "${DB_NAME}"
fi

echo "[$(date -Iseconds)] Restauração concluída com sucesso."
