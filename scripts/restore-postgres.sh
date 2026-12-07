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

BACKUP_FILE="$(cd "$(dirname "${BACKUP_FILE}")" && pwd)/$(basename "${BACKUP_FILE}")"

if [[ -f "${BACKUP_FILE}.sha256" ]]; then
  echo "[$(date -Iseconds)] Verificando integridade SHA-256..."
  # Verifica no diretório do arquivo e compara só o hash: funciona tanto com .sha256 de caminho
  # relativo (novos) quanto absoluto (backups antigos baixados do remoto para outro diretório).
  ESPERADO="$(awk '{print $1; exit}' "${BACKUP_FILE}.sha256")"
  ATUAL="$(sha256sum "${BACKUP_FILE}" | awk '{print $1}')"
  if [[ -z "${ESPERADO}" || "${ESPERADO}" != "${ATUAL}" ]]; then
    echo "ERRO: SHA-256 não confere para ${BACKUP_FILE}." >&2
    exit 1
  fi
  echo "[$(date -Iseconds)] SHA-256 OK."
else
  echo "[$(date -Iseconds)] AVISO: ${BACKUP_FILE}.sha256 não encontrado; integridade não verificada por hash."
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

# 1) Prepara e VALIDA o dump antes de tocar no banco. Arquivos .age são descriptografados para um
#    temporário (0600) para que um stream corrompido seja detectado por gzip -t ANTES do restore.
WORK_DIR="$(mktemp -d)"
GZ_FILE="${BACKUP_FILE}"
BACKEND_PARADO=false

restart_app() {
  if [[ "${BACKEND_PARADO}" == "true" ]]; then
    echo "[$(date -Iseconds)] Religando backend e web..."
    docker compose start backend web || echo "AVISO: falha ao religar backend/web; execute 'docker compose up -d'." >&2
    BACKEND_PARADO=false
  fi
}
on_exit() {
  restart_app
  rm -rf "${WORK_DIR}"
}
trap on_exit EXIT

if [[ "${BACKUP_FILE}" == *.age ]]; then
  if [[ -z "${AGE_IDENTITY_FILE:-}" || ! -f "${AGE_IDENTITY_FILE}" ]]; then
    echo "ERRO: Defina AGE_IDENTITY_FILE apontando para a chave privada 'age'." >&2
    exit 1
  fi
  GZ_FILE="${WORK_DIR}/restore.sql.gz"
  age -d -i "${AGE_IDENTITY_FILE}" -o "${GZ_FILE}" "${BACKUP_FILE}"
fi

echo "[$(date -Iseconds)] Validando compressão (gzip -t)..."
gzip -t "${GZ_FILE}"

# 2) Para backend e web: conexões ativas do HikariCP disputariam locks com o DROP/CREATE do dump
#    e gravações feitas durante o restore seriam perdidas.
echo "[$(date -Iseconds)] Parando backend e web durante a restauração..."
BACKEND_PARADO=true
docker compose stop backend web

# 3) Restaura em UMA transação (-1 / --single-transaction): se qualquer comando falhar, o PostgreSQL
#    faz rollback completo e o banco permanece exatamente como estava antes.
echo "[$(date -Iseconds)] Iniciando restauração transacional no banco '${DB_NAME}'..."
gunzip -c "${GZ_FILE}" | docker compose exec -T postgres \
  psql -1 -v ON_ERROR_STOP=1 -U "${DB_USER}" -d "${DB_NAME}"

echo "[$(date -Iseconds)] Restauração concluída com sucesso."
