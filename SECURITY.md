# Política e Diretrizes de Segurança — Tenório's Barber (`ProjetoBarber`)

## 1. Princípios Inegociáveis

1. **Superfície mínima na internet:** Apenas o reverse proxy **Caddy** (`80/tcp` e `443/tcp`) publica portas no host em produção. `postgres`, `backend` e `web` operam em redes Docker isoladas (`db_net`, `app_net`, `edge_net`).
2. **Negação por padrão (Deny-by-default):** Todas as rotas da API exigem autenticação JWT (`HS256`), exceto a lista mínima de catálogo público e autenticação em [`SecurityConfigurations.java`](backend/src/main/java/dev/vitor/barbearia/ProjetoBarber/security/SecurityConfigurations.java).
3. **Sem segredos no código ou imagem Docker:** Nenhum `.env`, chave privada, certificado ou dump SQL deve ser versionado nem incluído no contexto de build (`.gitignore` + `.dockerignore` + Gitleaks).
4. **Revogação imediata de sessão:** Alteração de senha, logout (`POST /api/auth/logout`) ou desativação de usuário/barbeiro/cliente invalida imediatamente todos os JWTs emitidos anteriormente via `token_version` e checagem ativa no banco (`SecurityFilter`).
5. **Segurança como código:** Headers, CSP, CORS, Rate Limiting, Limite de Payload, Firewall (`scripts/setup-firewall.sh`), Backup (`scripts/backup-postgres.sh`), CI (`ci.yml`, `codeql.yml`) e Dependabot são versionados no repositório.

---

## 2. Gestão e Rotação de Segredos

Gere todos os segredos de produção com alta entropia (nunca reutilize valores de dev ou de exemplos):

```bash
# Gerar JWT_SECRET (384 bits Base64)
openssl rand -base64 48

# Gerar INTERNAL_PROXY_SECRET (256+ bits)
openssl rand -base64 48

# Gerar DB_PASSWORD e GESTOR_SENHA
openssl rand -base64 32
```

### Procedimento em Caso de Vazamento de Segredo
Qualquer segredo que tenha sido commitado no Git, salvo em pasta sincronizada em nuvem (ex.: OneDrive/Dropbox) ou exposto em log deve ser tratado como **COMPROMETIDO**:

1. **Rotacione imediatamente** na VPS (`.env` com `chmod 600`): `JWT_SECRET`, `INTERNAL_PROXY_SECRET`, `DB_PASSWORD` (incluindo `ALTER USER ... WITH PASSWORD ...` no PostgreSQL) e `GESTOR_SENHA`.
2. **Reinicie os containers** (`docker compose up -d --force-recreate`) para invalidar sessões antigas.
3. **Remova do histórico Git** se houve push de credencial real usando `git filter-repo` (coordenado com a equipe) e habilite **GitHub Secret Scanning + Push Protection** nas configurações do repositório.

---

## 3. Fluxo de Proteção de Dados (LGPD)

- E-mails são normalizados (`trim` + `lowercase`) em toda a aplicação e protegidos por índices únicos case-insensitive (`LOWER(email)`).
- Logs de aplicação não devem registrar senhas, tokens, telefones completos nem nomes/e-mails em texto claro (use `SecurityUtils.maskEmail`).
- Backups PostgreSQL são gravados fora do repositório (`/var/backups/projetobarber`), com permissão `0600` e suporte a criptografia em repouso via `age` (`BACKUP_AGE_RECIPIENT`).
- Consulte [`docs/RELEASE-CHECKLIST.md`](docs/RELEASE-CHECKLIST.md) antes de cada deploy em produção.

---

## 4. Reporte de Vulnerabilidades

Se você identificar uma vulnerabilidade de segurança neste projeto:
- **Não** abra uma Issue pública com detalhes exploráveis.
- Reporte de forma privada pelo recurso **GitHub Security Advisories** ("Report a vulnerability") do repositório ou diretamente ao mantenedor responsável.
- Inclua passos de reprodução, impacto estimado e, se possível, sugestão de mitigação.
