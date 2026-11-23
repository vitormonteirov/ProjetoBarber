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
   - Para subir apenas o banco PostgreSQL localmente via Docker:
     ```bash
     docker compose up -d postgres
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

### 4. Deploy em Produção (VPS / Docker Compose)
1. Copie `.env.example` para `.env` na raiz do projeto e configure `DB_PASSWORD`, `JWT_SECRET`, `GESTOR_SENHA` e `CORS_ALLOWED_ORIGINS`.
2. Suba toda a stack (PostgreSQL 16 + Backend Java 21 + Web Next.js 15 Standalone):
   ```bash
   docker compose up -d --build
   ```

### 4. Backup Automatizado do PostgreSQL (VPS)
O script [`scripts/backup-postgres.sh`](scripts/backup-postgres.sh) gera dumps comprimidos (`.sql.gz`) via `docker compose exec -T postgres pg_dump` com retenção automática de **14 dias**:
```bash
chmod +x scripts/backup-postgres.sh
# Adicione ao crontab da VPS (ex.: todos os dias às 03:00):
# 0 3 * * * /opt/ProjetoBarber/scripts/backup-postgres.sh >> /var/log/barber-backup.log 2>&1
```

### 5. Integração Contínua (CI)
Todos os pushes e pull requests nas branches principais executam automaticamente a suíte JUnit 5 em **Java 21** via [`.github/workflows/ci.yml`](.github/workflows/ci.yml).

