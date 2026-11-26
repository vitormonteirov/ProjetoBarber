#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Firewall como Código (UFW) para VPS Ubuntu/Debian — Tenório's Barber
# Expõe SOMENTE SSH (com rate-limit), HTTP (80) e HTTPS (443).
# PostgreSQL (5432), Backend (8080) e Web (3000) permanecem inacessíveis da internet.
#
# ATENÇÃO:
# - Antes de executar, valide que sua chave SSH funciona e confira SSH_PORT.
# - Execute como root: sudo SSH_PORT=22 ./scripts/setup-firewall.sh
# - Em provedores de nuvem (AWS, Hetzner, DigitalOcean, Oracle), replique esta
#   mesma política (apenas 22/80/443) no Firewall/Security Group do provedor.
# ==============================================================================

if [[ "${EUID}" -ne 0 ]]; then
  echo "ERRO: Execute este script como root (sudo)." >&2
  exit 1
fi

if ! command -v ufw >/dev/null 2>&1; then
  echo "ERRO: UFW não encontrado. Instale com: apt-get update && apt-get install -y ufw" >&2
  exit 1
fi

SSH_PORT="${SSH_PORT:-22}"

echo "[FIREWALL] Aplicando política deny-by-default..."
ufw default deny incoming
ufw default allow outgoing

echo "[FIREWALL] Liberando SSH (porta ${SSH_PORT}/tcp) com proteção contra força bruta..."
ufw limit "${SSH_PORT}/tcp" comment "SSH rate-limited"

echo "[FIREWALL] Liberando HTTP (80/tcp) para desafio ACME/redirect e HTTPS (443/tcp)..."
ufw allow 80/tcp comment "Caddy HTTP redirect and ACME"
ufw allow 443/tcp comment "Caddy HTTPS TLS"

echo "[FIREWALL] Bloqueando explicitamente portas internas (5432, 8080, 3000)..."
ufw deny 5432/tcp comment "Deny external PostgreSQL"
ufw deny 8080/tcp comment "Deny external Spring Boot backend"
ufw deny 3000/tcp comment "Deny external Next.js web"

ufw --force enable
ufw status verbose

cat <<'EOF'
[FIREWALL] Concluído.
[ATENÇÃO — DOCKER vs UFW]:
  O Docker manipula diretamente iptables (cadeia FORWARD/DOCKER), podendo contornar regras
  INPUT do UFW se algum container publicar portas em 0.0.0.0.
  1. Em produção (docker-compose.yml), APENAS o Caddy deve publicar portas (80 e 443);
     postgres (5432), backend (8080) e web (3000) ficam em redes internas sem `ports:`.
  2. Replique o bloqueio no Firewall/Security Group do provedor da VPS (liberar só 22, 80 e 443).
  3. Valide após o deploy com `ss -tulpn` que nenhuma porta interna escuta em `0.0.0.0`.
  4. Caso publique outro serviço Docker nesta VPS, restrinja tráfego na cadeia `DOCKER-USER`
     do iptables ou adote ufw-docker.
  5. Endureça `/etc/ssh/sshd_config` (`PermitRootLogin no`, `PasswordAuthentication no`).
EOF

