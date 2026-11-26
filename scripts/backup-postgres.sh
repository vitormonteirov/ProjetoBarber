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

# Impede duas execuções simultâneas (cron sobreposto ou execução manual durante o cron).
LOCK_FILE="${BACKUP_DIR}/.backup.lock"
exec 9>"${LOCK_FILE}"
if ! flock -n 9; then
  echo "[$(date -Iseconds)] ERRO: Outro backup já está em execução (lock: ${LOCK_FILE})." >&2
  exit 1
fi

# Dead-man's switch opcional (ex.: Healthchecks.io): avisa se o backup falhar OU deixar de rodar.
HEALTHCHECK_URL="${BACKUP_HEALTHCHECK_URL:-$(read_env_var BACKUP_HEALTHCHECK_URL "${ENV_FILE}")}"
ping_healthcheck() {
  local suffix="$1"
  if [[ -n "${HEALTHCHECK_URL}" ]] && command -v curl >/dev/null 2>&1; then
    curl -fsS -m 10 --retry 3 -o /dev/null "${HEALTHCHECK_URL}${suffix}" || true
  fi
}
on_exit() {
  local status=$?
  cleanup
  if [[ ${status} -ne 0 ]]; then
    ping_healthcheck "/fail"
  fi
}
trap on_exit EXIT
ping_healthcheck "/start"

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
# Caminho RELATIVO no .sha256: permite verificar com `sha256sum -c` após baixar o backup
# do remoto (rclone) para qualquer outro diretório.
(cd "$(dirname "${FINAL_FILE}")" && sha256sum "$(basename "${FINAL_FILE}")") > "${FINAL_FILE}.sha256"
chmod 600 "${FINAL_FILE}.sha256"

echo "[$(date -Iseconds)] Backup concluído e verificado: ${FINAL_FILE}"

# ------------------------------------------------------------------------------
# Cópia externa (offsite): um backup que vive só na própria VPS se perde junto com ela.
# Ative definindo BACKUP_RCLONE_REMOTE (ex.: "b2:meu-bucket/projetobarber") após configurar
# o remote com `rclone config`. Por segurança (LGPD), só envia para terceiros backups
# criptografados com 'age' — exige BACKUP_AGE_RECIPIENT.
# ------------------------------------------------------------------------------
RCLONE_REMOTE="${BACKUP_RCLONE_REMOTE:-$(read_env_var BACKUP_RCLONE_REMOTE "${ENV_FILE}")}"
REMOTE_RETENTION_DAYS="${BACKUP_REMOTE_RETENTION_DAYS:-$(read_env_var BACKUP_REMOTE_RETENTION_DAYS "${ENV_FILE}")}"
REMOTE_RETENTION_DAYS="${REMOTE_RETENTION_DAYS:-30}"

if [[ -n "${RCLONE_REMOTE}" ]]; then
  if [[ "${FINAL_FILE}" != *.age ]]; then
    echo "[$(date -Iseconds)] ERRO: BACKUP_RCLONE_REMOTE definido, mas o backup não está criptografado. Configure BACKUP_AGE_RECIPIENT." >&2
    exit 1
  fi
  if ! command -v rclone >/dev/null 2>&1; then
    echo "[$(date -Iseconds)] ERRO: BACKUP_RCLONE_REMOTE definido, mas o binário 'rclone' não está instalado." >&2
    exit 1
  fi
  rclone copy --immutable "${FINAL_FILE}" "${RCLONE_REMOTE}/"
  rclone copy --immutable "${FINAL_FILE}.sha256" "${RCLONE_REMOTE}/"
  # Confere que o arquivo remoto tem o mesmo tamanho/hash do local antes de considerar sucesso
  rclone check --one-way --include "$(basename "${FINAL_FILE}")" "$(dirname "${FINAL_FILE}")" "${RCLONE_REMOTE}/"
  echo "[$(date -Iseconds)] Cópia externa concluída e verificada em ${RCLONE_REMOTE}."
  rclone delete --min-age "${REMOTE_RETENTION_DAYS}d" --include "barber_db_*" "${RCLONE_REMOTE}/"
  echo "[$(date -Iseconds)] Retenção remota aplicada (${REMOTE_RETENTION_DAYS} dias)."
else
  echo "[$(date -Iseconds)] AVISO: Sem cópia externa. Defina BACKUP_RCLONE_REMOTE para não perder os backups junto com a VPS."
fi

# Remove backups e checksums mais antigos que RETENTION_DAYS dias
find "${BACKUP_DIR}" -maxdepth 1 -type f \( -name "barber_db_*.sql.gz" -o -name "barber_db_*.sql.gz.age" -o -name "barber_db_*.sha256" \) -mtime +"${RETENTION_DAYS}" -delete
echo "[$(date -Iseconds)] Limpeza concluída (retenção: ${RETENTION_DAYS} dias)."
ping_healthcheck ""
