# 💈 Tenorio's Barber - Sistema de Barbearia

Sistema fullstack de alta precisão para a **Tenorio's Barber**, gerenciando agendamentos, clientes, serviços e barbeiros.

## 📁 Estrutura do Repositório (Opção A)

O projeto adota uma estrutura modular desacoplada com contratos compartilhados:

```text
ProjetoBarber/
│
├── backend/                   # API REST em Java 21 com Spring Boot 4
│   ├── src/                   # Controllers, Services, Repositories, DTOs e Migrations Flyway
│   ├── pom.xml                # Gerenciador de dependências Maven
│   └── mvnw / mvnw.cmd        # Maven Wrapper
│
├── shared/                    # Contratos TypeScript, design tokens (WCAG AA) e formatadores BR
│   ├── types/api.ts           # Interfaces alinhadas aos DTOs Java
│   ├── theme/tokens.ts        # Paleta, espaçamentos, raios e alvos de toque (>= 44px)
│   └── utils/formatters.ts    # Moeda R$, datas dd/mm/aaaa, WhatsApp e erros RFC 7807
│
├── web/                       # Painel administrativo e vitrine web em Next.js 15 + Tailwind CSS
│   └── src/                   # Vitrine (/), Agendar (/agendar), Cliente, Barbeiro e Gestor
│
├── mobile/                    # App mobile em React Native / Expo (Expo Router)
│   └── app/                   # Vitrine, Agendamento 4 etapas, Meus Horários, Agenda e Conta
│
└── .gitignore                 # Regras de ignore para Java, Web e Mobile
```

---

## 🚀 Como Executar o Projeto

### 1. Back-end (API Spring Boot)
1. Certifique-se de ter o **Java 21** instalado e o **Docker Desktop** ativo (ou um **PostgreSQL 16** local acessível em `localhost:5432`, banco `barber_db`).
   - Para subir apenas o banco PostgreSQL localmente via Docker (sem precisar configurar `.env` de produção):
     ```bash
     docker compose -f docker-compose.local-db.yml up -d
     ```
2. Navegue até a pasta do backend:
   ```bash
   cd backend
   ```
3. Execute o Spring Boot:
   ```bash
   ./mvnw spring-boot:run
   ```
   *(Ou no Windows via PowerShell: `.\mvnw.cmd spring-boot:run` ou pela sua IDE como IntelliJ).*
   *(Os testes automatizados `.\mvnw.cmd test` utilizam **Testcontainers** com `postgres:16-alpine` via Docker).*
4. A API estará disponível em: `http://localhost:8080/api`

### 2. Web (Next.js)
1. Entre na pasta `web/` e inicie o servidor de desenvolvimento:
   ```bash
   cd web
   npm run dev
   ```
2. Acesse `http://localhost:3000` (as chamadas `/api/*` são encaminhadas via proxy para `http://127.0.0.1:8080` ou `BACKEND_URL`).

### 3. Mobile (React Native / Expo)
1. Entre na pasta `mobile/` e inicie o Expo:
   ```bash
   cd mobile
   npx expo start
   ```
2. Leia o QR Code no aplicativo **Expo Go** ou pressione `a` para emulador Android. Consulte [`mobile/README.md`](mobile/README.md) para detalhes de rede local.

### 4. Deploy em Produção (VPS / Docker Compose + TLS Automático)
1. Configure o firewall da VPS (apenas portas `22`, `80` e `443` abertas):
   ```bash
   sudo ./scripts/setup-firewall.sh
   ```
2. Copie `.env.example` para `.env` na raiz do projeto (`chmod 600 .env`) e preencha `APP_DOMAIN`, `APP_BASE_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `GESTOR_SENHA`, `INTERNAL_PROXY_SECRET` e `CORS_ALLOWED_ORIGINS` (HTTPS). Opcional, mas recomendado: `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD` e `MAIL_FROM` para o "Esqueci minha senha" enviar e-mail (sem SMTP, o Gestor gera o link de redefinição na aba **Acessos** e envia por WhatsApp).
3. Suba toda a stack (Caddy TLS Proxy + PostgreSQL 16 + Backend Java 21 + Web Next.js 15 Standalone):
   ```bash
   docker compose up -d --build
   ```
   *(Para desenvolvimento local sem domínio TLS, use o override: `docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build`.)*
   *(Com SMTP configurado, inclua o override que libera a saída do backend para o provedor de e-mail: `docker compose -f docker-compose.yml -f docker-compose.mail.yml up -d --build`.)*

### 5. Backup e Restauração do PostgreSQL (VPS)
O script [`scripts/backup-postgres.sh`](scripts/backup-postgres.sh) gera dumps comprimidos e verificados (`gzip -t` + `sha256sum`) em `/var/backups/projetobarber` (fora do repositório), com retenção de **14 dias** e suporte opcional a criptografia `age` (`BACKUP_AGE_RECIPIENT`):
```bash
chmod +x scripts/backup-postgres.sh scripts/restore-postgres.sh
# Adicione ao crontab da VPS (ex.: todos os dias às 03:00):
# 0 3 * * * /opt/ProjetoBarber/scripts/backup-postgres.sh >> /var/log/barber-backup.log 2>&1
```
Para restauração controlada, utilize [`scripts/restore-postgres.sh`](scripts/restore-postgres.sh).

### 6. Segurança, Operação e Integração Contínua (CI/CD)
- **CI (`.github/workflows/ci.yml`):** Executa testes Java 21 (unitários + Testcontainers PostgreSQL 16), validação/build/audit do Web, typecheck e lint do Mobile, varredura de segredos (**Gitleaks**), lint de scripts (**ShellCheck**) e Dockerfiles (**Hadolint**), além de análise SCA/IaC e de imagens (**Trivy**), com varredura semanal agendada.
- **SAST (`.github/workflows/codeql.yml`):** Análise estática CodeQL para Java e TypeScript/JavaScript.
- **Diretrizes, Release e Operação:** Consulte [`SECURITY.md`](SECURITY.md), [`docs/RELEASE-CHECKLIST.md`](docs/RELEASE-CHECKLIST.md) e [`docs/RUNBOOK.md`](docs/RUNBOOK.md).

