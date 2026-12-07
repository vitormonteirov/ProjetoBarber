# Checklist de Release — Segurança e Confiabilidade (Produção)

Execute esta lista **antes de cada deploy em produção** na VPS. Nenhum item crítico deve ficar pendente.

---

## 1. Código, Testes e CI
- [ ] Pipeline [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) verde na branch/PR:
  - [ ] `backend-tests`: 100% dos testes JUnit 5 + Testcontainers PostgreSQL 16 aprovados
  - [ ] `web-checks`: `typecheck`, `lint`, `build` e `npm audit --omit=dev --audit-level=high` aprovados
  - [ ] `mobile-checks`: `npx tsc --noEmit` aprovado
  - [ ] `secret-scan`: Gitleaks sem vazamentos
  - [ ] `container-iac-scan`: ShellCheck, Hadolint e Trivy sem achados `CRITICAL`/`HIGH`
- [ ] Workflow [`codeql.yml`](../.github/workflows/codeql.yml) verde (o job falha em achados high/critical; revise também o artefato `codeql-sarif-*` para achados menores).
- [ ] Migrações Flyway (`backend/src/main/resources/db/migration/V*.sql`) revisadas e compatíveis com rollback/backup.

---

## 2. Segredos e Configuração (`.env` na VPS)
- [ ] Arquivo `.env` fora do Git, com permissão restrita: `chmod 600 .env`.
- [ ] `SPRING_PROFILES_ACTIVE=prod` e `SWAGGER_ENABLED=false`.
- [ ] `JWT_SECRET` gerado aleatoriamente (>= 32 bytes, único por ambiente).
- [ ] `INTERNAL_PROXY_SECRET` gerado aleatoriamente (>= 32 bytes), idêntico no `web` e `backend`.
- [ ] `APP_BASE_URL` configurado com `https://<APP_DOMAIN>` público (sem `http://` ou `localhost`).
- [ ] SMTP configurado (`SMTP_HOST`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `MAIL_FROM`) com `-f docker-compose.mail.yml` quando disponível; sem SMTP no lançamento, confirmar fluxo de geração de link pelo Gestor em **Acessos** (ver [`docs/RUNBOOK.md`](RUNBOOK.md)).
- [ ] Expediente semanal de cada barbeiro e feriados do ano cadastrados (Gestor → aba **Horários e Feriados**).
- [ ] `DB_PASSWORD` e `GESTOR_SENHA` fortes, únicos e nunca reutilizados de dev.
- [ ] `CORS_ALLOWED_ORIGINS` contendo **apenas** origens `https://` exatas de produção (sem `*`, sem `localhost`).
- [ ] `APP_DOMAIN` configurado com DNS apontando para o IP público da VPS (para emissão automática de certificado TLS pelo Caddy).
- [ ] DNS direto: `CADDY_TRUSTED_PROXIES` ausente. Atrás da Cloudflare (proxy laranja): `CADDY_TRUSTED_PROXIES` com as faixas atuais de https://www.cloudflare.com/ips/ (senão todos os clientes compartilham o IP da CF e o rate limit bloqueia todo mundo).

---

## 3. Infraestrutura, Rede e Firewall (VPS)
- [ ] Firewall UFW aplicado (`sudo ./scripts/setup-firewall.sh`) e replicado no Firewall/Security Group do provedor: apenas portas `22` (limit), `80` e `443` abertas.
- [ ] SSH endurecido em `/etc/ssh/sshd_config`: `PermitRootLogin no`, `PasswordAuthentication no`, apenas autenticação por chave pública.
- [ ] Verificado via `ss -tulpn` que `5432` (PostgreSQL), `8080` (Backend) e `3000` (Web) **não** escutam em `0.0.0.0`.
- [ ] TLS verificado externamente: HTTP (`:80`) redireciona para HTTPS (`:443`), certificado válido, header `Strict-Transport-Security` presente, `Server` e `X-Powered-By` ausentes.

---

## 4. Validação Pós-Deploy (Smoke Tests)
- [ ] `https://<APP_DOMAIN>/api/health` responde `200 OK` com `Cache-Control: no-store`.
- [ ] `https://<APP_DOMAIN>/api/health/ready` responde `200` com `{"status":"ok","backend":"up"}` e está cadastrado no monitor de uptime.
- [ ] `https://<APP_DOMAIN>/actuator/health` retorna `404` pela borda Caddy.
- [ ] `https://<APP_DOMAIN>/api/..%2factuator%2fhealth` retorna `400` ou `404` (path traversal bloqueado).
- [ ] Login, agendamento, cancelamento e logout (`POST /api/auth/logout`) validados; token antigo retorna `401` após logout.
- [ ] Logs sem erros críticos e sem PII exposta (`docker compose logs --tail=100`).

---

## 5. Backup, Restauração e Rollback
- [ ] Backup manual executado **antes** de aplicar novas migrações Flyway: `./scripts/backup-postgres.sh`.
- [ ] `BACKUP_AGE_RECIPIENT` configurado para criptografia em repouso e chave privada guardada em cofre offline.
- [ ] Cron diário ativo (`0 3 * * *`) e teste periódico de restauração validado em ambiente de staging (`./scripts/restore-postgres.sh`).
- [ ] Tag/commit anterior conhecido para rollback rápido (`git checkout <tag> && docker compose up -d --build`).

---

## 6. Build Mobile (Quando Houver Release EAS)
- [ ] `EXPO_PUBLIC_API_URL` definido com `https://<APP_DOMAIN>/api` no perfil de produção EAS.
- [ ] Verificado que o card de troca manual de servidor **não** aparece no build de release (`!__DEV__`).
- [ ] `android.allowBackup` = `false` mantido em [`mobile/app.json`](../mobile/app.json).
