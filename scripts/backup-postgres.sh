#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Script de Backup Automatizado do PostgreSQL (Docker Compose / VPS)
# Uso sugerido no crontab (todo dia às 03:00):
#   0 3 * * * /caminho/para/ProjetoBarber/scripts/backup-postgres.sh >> /var/log/barber-backup.log 2>&1
# ==============================================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-${PROJECT_ROOT}/backups}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"

cd "${PROJECT_ROOT}"

# Carrega variáveis do .env se existir
if [[ -f "${PROJECT_ROOT}/.env" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "${PROJECT_ROOT}/.env"
  set +a
fi

DB_NAME="${POSTGRES_DB:-barber_db}"
DB_USER="${DB_USERNAME:-barber_user}"
TIMESTAMP="$(date +"%Y%m%d_%H%M%S")"
BACKUP_FILE="${BACKUP_DIR}/barber_db_${TIMESTAMP}.sql.gz"
TMP_FILE="${BACKUP_FILE}.tmp"

mkdir -p "${BACKUP_DIR}"

echo "[$(date -Iseconds)] Iniciando backup do banco '${DB_NAME}'..."

docker compose exec -T postgres pg_dump \
  -U "${DB_USER}" \
  -d "${DB_NAME}" \
  --clean \
  --if-exists \
  --no-owner \
  --no-acl | gzip -9 > "${TMP_FILE}"

if [[ ! -s "${TMP_FILE}" ]]; then
  echo "[$(date -Iseconds)] ERRO: Arquivo de backup gerado está vazio." >&2
  rm -f "${TMP_FILE}"
  exit 1
fi

mv "${TMP_FILE}" "${BACKUP_FILE}"
echo "[$(date -Iseconds)] Backup concluído: ${BACKUP_FILE}"

# Remove backups mais antigos que RETENTION_DAYS dias
find "${BACKUP_DIR}" -type f -name "barber_db_*.sql.gz" -mtime +"${RETENTION_DAYS}" -delete
echo "[$(date -Iseconds)] Limpeza concluída (retenção: ${RETENTION_DAYS} dias)."
