#!/usr/bin/env bash
set -euo pipefail
umask 077

# ==============================================================================
# Script de Backup Automatizado e Seguro do PostgreSQL (Docker Compose / VPS)
# - Armazena dumps FORA do diretório do repositório (/var/backups/projetobarber)
# - Permissões restritas (umask 077, dir 0700, arquivo 0600)
# - Leitura segura de chaves específicas do .env (sem executar 'source')
# - Verifica integridade com gzip -t e suporta criptografia em repouso via 'age'
#
# Uso sugerido no crontab (todo dia às 03:00):
#   0 3 * * * /caminho/para/ProjetoBarber/scripts/backup-postgres.sh >> /var/log/barber-backup.log 2>&1
# ==============================================================================

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/projetobarber}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"

read_env_var() {
  local key="$1"
  local file="$2"
  if [[ -f "${file}" ]]; then
    grep -E "^${key}=" "${file}" | tail -n 1 | cut -d '=' -f 2- | tr -d '\r' | sed -E 's/^["'"'"'](.*)["'"'"']$/\1/' || true
  fi
}

ENV_FILE="${PROJECT_ROOT}/.env"
DB_NAME="${POSTGRES_DB:-$(read_env_var POSTGRES_DB "${ENV_FILE}")}"
DB_NAME="${DB_NAME:-barber_db}"
DB_USER="${DB_USERNAME:-$(read_env_var DB_USERNAME "${ENV_FILE}")}"
DB_USER="${DB_USER:-barber_user}"
AGE_RECIPIENT="${BACKUP_AGE_RECIPIENT:-$(read_env_var BACKUP_AGE_RECIPIENT "${ENV_FILE}")}"

TIMESTAMP="$(date +"%Y%m%d_%H%M%S")"
BASE_FILE="${BACKUP_DIR}/barber_db_${TIMESTAMP}.sql.gz"
TMP_FILE="${BASE_FILE}.tmp"
FINAL_FILE="${BASE_FILE}"

cleanup() {
  rm -f "${TMP_FILE}" "${TMP_FILE}.age"
}
trap cleanup EXIT

mkdir -p -m 700 "${BACKUP_DIR}"
chmod 700 "${BACKUP_DIR}"

cd "${PROJECT_ROOT}"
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
  exit 1
fi

# Valida integridade do arquivo comprimido antes de promover
if ! gzip -t "${TMP_FILE}"; then
  echo "[$(date -Iseconds)] ERRO: Arquivo de backup corrompido (falha em gzip -t)." >&2
  exit 1
fi

if [[ -n "${AGE_RECIPIENT}" ]]; then
  if ! command -v age >/dev/null 2>&1; then
    echo "[$(date -Iseconds)] ERRO: BACKUP_AGE_RECIPIENT definido, mas o binário 'age' não está instalado." >&2
    exit 1
  fi
  age -r "${AGE_RECIPIENT}" -o "${TMP_FILE}.age" "${TMP_FILE}"
  rm -f "${TMP_FILE}"
  FINAL_FILE="${BASE_FILE}.age"
  mv "${TMP_FILE}.age" "${FINAL_FILE}"
else
  echo "[$(date -Iseconds)] AVISO: Backup sem criptografia em repouso. Configure BACKUP_AGE_RECIPIENT para ativar criptografia 'age'."
  mv "${TMP_FILE}" "${FINAL_FILE}"
fi

chmod 600 "${FINAL_FILE}"
sha256sum "${FINAL_FILE}" > "${FINAL_FILE}.sha256"
chmod 600 "${FINAL_FILE}.sha256"

echo "[$(date -Iseconds)] Backup concluído e verificado: ${FINAL_FILE}"

# Remove backups e checksums mais antigos que RETENTION_DAYS dias
find "${BACKUP_DIR}" -maxdepth 1 -type f \( -name "barber_db_*.sql.gz" -o -name "barber_db_*.sql.gz.age" -o -name "barber_db_*.sha256" \) -mtime +"${RETENTION_DAYS}" -delete
echo "[$(date -Iseconds)] Limpeza concluída (retenção: ${RETENTION_DAYS} dias)."
