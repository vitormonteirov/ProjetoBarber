# Runbook Operacional — Tenório's Barber (VPS / Docker Compose)

Guia rápido de operação, deploy, backup, rollback e resposta a incidentes para produção.

---

## 1. Deploy Padrão (Com Backup Preventivo)

```bash
cd /opt/ProjetoBarber
./scripts/backup-postgres.sh                   # obrigatório antes de aplicar novas migrações Flyway
git fetch --tags && git pull --ff-only
docker compose up -d --build
docker compose ps
```

*(Com SMTP ativo, adicione `-f docker-compose.mail.yml` ao comando `docker compose`.)*

### Verificação Rápida Pós-Deploy (Smoke Check)
```bash
curl -fsSI "https://${APP_DOMAIN}/api/health"          # liveness do web: 200 OK e Cache-Control: no-store
curl -fsS  "https://${APP_DOMAIN}/api/health/ready"    # readiness: 200 {"status":"ok"} só com backend + PostgreSQL de pé
curl -sS -o /dev/null -w "%{http_code}\n" "https://${APP_DOMAIN}/actuator/health"  # deve retornar 404
docker compose logs --tail=80 backend web caddy
```

---

## 2. Rollback Rápido

Se uma release introduzir regressão funcional (sem quebra incompatível de schema):

```bash
cd /opt/ProjetoBarber
git checkout <tag-ou-commit-anterior>
docker compose up -d --build
```

Se uma migração Flyway precisar ser revertida, restaure o dump tirado antes do deploy:

```bash
./scripts/restore-postgres.sh /var/backups/projetobarber/<arquivo>.sql.gz
```

---

## 3. Triagem de Incidentes (`X-Correlation-Id`)

Toda resposta de erro RFC 7807 inclui `correlationId` (espelhado no header `X-Correlation-Id`). Para localizar a requisição exata nos logs do backend:

```bash
docker compose logs --since 1h backend | grep "<correlationId>"
```

### Sinais de Alerta Comuns
- **`[AUTH LOCKOUT]`**: 5+ falhas de login na mesma conta (espera progressiva: 30s, 1min, 5min e 15min; redefinir a senha libera na hora). Verifique tentativa de credential stuffing.
- **`[RATE LIMIT]`**: Excesso de requisições por IP (`HTTP 429`).
- **`[AUDITORIA CAIXA]`**: Conclusão de atendimento com `valorPago` divergente do `valorTabela` — revisar com o barbeiro/gestor.
- **`[AUDITORIA BALCAO]`**: Barbeiro agendou atendimento na agenda de outro profissional (regra colaborativa de balcão).

---

## 4. Redefinição de Senha Sem SMTP (Fluxo de Lançamento)

Enquanto um provedor SMTP não estiver configurado:
1. O cliente ou barbeiro solicita recuperação via WhatsApp ao Gestor.
2. O Gestor acessa **Painel Gestor → Acessos**, gera o link único de redefinição (válido por 1 hora, uso único) e envia diretamente pelo WhatsApp.
3. Tokens expirados (>24h) ou antigos (>30d) são limpos automaticamente às 03:00 BRT (`TokenRedefinicaoCleanupJob`).

---

## 5. Rotação de Segredos (`.env`)

1. Gere novos segredos (>= 32 bytes):
   ```bash
   openssl rand -base64 48
   ```
2. Atualize `.env` (`chmod 600 .env`):
   - **`JWT_SECRET`**: ao rotacionar e reiniciar o `backend`, todas as sessões ativas expiram imediatamente (usuários fazem novo login).
   - **`INTERNAL_PROXY_SECRET`**: atualize **simultaneamente** e recrie `web` e `backend` (`docker compose up -d --force-recreate backend web`).
   - **`DB_PASSWORD`**: altere a senha no PostgreSQL (`ALTER USER ... WITH PASSWORD ...`), atualize `.env` e reinicie `backend`.

---

## 6. Backup e Teste de Restauração

- **Cron diário (03:00):** `0 3 * * * /opt/ProjetoBarber/scripts/backup-postgres.sh >> /var/log/barber-backup.log 2>&1`
- **Cópia off-site:** sincronize `/var/backups/projetobarber` (preferencialmente criptografado com `age` via `BACKUP_AGE_RECIPIENT`) para storage externo (S3/Backblaze/R2).
- **Drill mensal:** teste `./scripts/restore-postgres.sh` em ambiente de staging para validar integridade real do dump.
- **Alerta de backup:** defina `BACKUP_HEALTHCHECK_URL` (ex.: Healthchecks.io, grátis). O script pinga `/start`, sucesso e `/fail`; se o cron parar de rodar, o serviço avisa por e-mail/Telegram.
- **Restauração:** `./scripts/restore-postgres.sh <arquivo>` valida SHA-256 e `gzip -t` (descriptografando `.age` para um temporário antes), **para `backend` e `web`**, restaura com `psql -1` (transação única: qualquer erro faz rollback total e o banco fica como estava) e religa os containers ao final, mesmo em caso de falha.

## 7. Monitoramento e Métricas

- **Uptime externo:** cadastre `https://<APP_DOMAIN>/api/health/ready` (responde `503` se o backend ou o PostgreSQL caírem; resultado em cache de 10s) no UptimeRobot/BetterStack (plano grátis, intervalo de 1–5 min) ou num container Uptime Kuma.
- **Access log da borda:** `docker compose logs caddy` (JSON; `Authorization`/`Cookie` são removidos).
- **Métricas Prometheus:** `GET /actuator/prometheus` no backend, acessível **somente** de redes internas Docker/loopback (bloqueado no Caddy e fora do proxy `/api/**`). Para coletar, adicione um Prometheus/Grafana Agent na rede `app_net`. Teste rápido na VPS:
  `docker compose exec web wget -qO- http://backend:8080/actuator/prometheus | grep barber_`
- **Métricas de negócio:** `barber_agendamentos_criados_total`, `barber_conflitos_total` (409), `barber_auth_login_falhas_total`, `barber_ratelimit_bloqueios_total{escopo}` (429) e `barber_email_falhas_total`, além das automáticas (`http_server_requests_seconds` por status, `hikaricp_connections_*`, JVM).
- **Versão em produção:** `GET /actuator/info` (Gestor) mostra versão e horário do build.
