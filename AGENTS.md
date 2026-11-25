# AGENTS.md — Contexto e Diretrizes do Projeto Tenório's Barber (`ProjetoBarber`)

> **Regra de Manutenção Contínua:** Este arquivo reflete o estado real do repositório. Sempre que houver alterações de **versões de linguagem, frameworks, bibliotecas principais, imagens Docker, estrutura de pastas, endpoints públicos/privados ou regras arquiteturais** que possam tornar estas instruções imprecisas ou prejudicar a leitura/geração de código, **atualize este `AGENTS.md` no mesmo ciclo de alterações**.

---

## 1. Visão Geral do Projeto

- **Produto:** Sistema fullstack single-tenant para a **Tenório's Barbearia** (agendamentos online, fila de atendimento, caixa/histórico imutável, cálculo de comissões, bloqueios de agenda, programa de fidelidade e gestão de equipe/serviços).
- **Idioma de UI, domínio e comunicação:** Português do Brasil (`pt-BR`), fuso horário padrão `America/Sao_Paulo` e moeda BRL (`R$`).
- **Deploy alvo:** VPS via **Docker Compose** (`caddy:2.9.1-alpine` TLS proxy + `postgres:16.8-alpine` + `backend` Java 21 + `web` Next.js Standalone) em redes segmentadas (`edge_net`, `app_net`, `db_net`).

---

## 2. Matriz de Versões Atuais (Referência Obrigatória)

*Última conferência com os manifestos do projeto:* `pom.xml`, `web/package.json`, `mobile/package.json`, `Dockerfiles` e `docker-compose.yml`.

### Backend (`backend/pom.xml`, `backend/Dockerfile`, `.mvn/wrapper/maven-wrapper.properties`)
| Componente | Versão Atual | Observações |
| :--- | :--- | :--- |
| **Java (JDK/JRE)** | `21` (`eclipse-temurin:21.0.13.1_2-*-alpine`) | Virtual Threads habilitadas (`spring.threads.virtual.enabled=true`), `exec` PID 1 e `app.jar` somente leitura |
| **Spring Boot** | `4.1.1` | Não fazer downgrade sem necessidade; resolvido via Maven Central |
| **Apache Maven (Wrapper)** | `3.9.16` (`wrapperVersion=3.3.4`) | `distributionType=only-script` — usar `./mvnw` / `.\mvnw.cmd` |
| **Apache Tomcat** | `11.0.26` | Overridden via `<tomcat.version>`; `server.forward-headers-strategy=none` |
| **Logback** | `1.6.3` | Overridden via `<logback.version>` |
| **Jackson BOM** | `3.1.7` | Overridden via `<jackson-bom.version>` |
| **JJWT (`io.jsonwebtoken`)** | `0.12.6` | `jjwt-api`, `jjwt-impl`, `jjwt-jackson`; algoritmo fixado em `HS256` com `jti` e `tv` (`tokenVersion`) |
| **Springdoc OpenAPI UI** | `3.2.0` | Compatível com Spring Boot 4.1; desabilitado por padrão em `prod` |
| **PostgreSQL Driver / DB** | `postgresql` (runtime) / `postgres:16.8-alpine` | Todos os perfis (`dev`, `prod` e testes) utilizam PostgreSQL + Flyway (`ddl-auto=validate`) |
| **Testcontainers** | `2.0.5` (`testcontainers-postgresql`, `spring-boot-testcontainers`) | Suítes de integração executam contra `postgres:16-alpine` real via Docker |

### Web (`web/package.json`, `web/Dockerfile`)
| Componente | Versão Atual | Observações |
| :--- | :--- | :--- |
| **Node.js (Docker)** | `22.23.5-alpine` | Multi-stage build com `output: 'standalone'`, usuário não-root, `/app` somente leitura e healthcheck em `/api/health` |
| **Next.js** | `^15.1.0` | App Router + Route Handler proxy endurecido em `web/src/app/api/[...path]/route.ts` |
| **React / React DOM** | `^19.0.0` | Tipos `@types/react` e `@types/react-dom` `^19.0.0` |
| **TypeScript** | `^5.7.2` | `strict: true`, path alias `@/*` e `@shared/*` (`../shared/*`) |
| **Tailwind CSS** | `^4.0.0` | Com `@tailwindcss/postcss` `^4.0.0` |
| **TanStack React Query** | `^5.62.0` | Gerenciamento de cache/estado assíncrono (limpo em logout/401/troca de conta) |
| **Lucide React** | `^0.468.0` | Ícones |
| **ESLint** | `^9.16.0` | `eslint-config-next` `^15.1.0` |

### Mobile (`mobile/package.json`)
| Componente | Versão Atual | Observações |
| :--- | :--- | :--- |
| **Expo SDK** | `~58.0.26` | Ler sempre [`mobile/AGENTS.md`](mobile/AGENTS.md) antes de editar APIs Expo |
| **Expo Router** | `~58.0.32` | Rotas tipadas em `mobile/app/` |
| **React Native** | `0.88.1` | `react` `19.3.0`; `android.allowBackup: false`; HTTPS obrigatório em `!__DEV__` |
| **TypeScript** | `~6.0.3` | Path alias `@/*` e `@shared/*` (`../shared/*`) |
| **TanStack React Query** | `^5.108.0` | Estado assíncrono |
| **Lucide React Native** | `^1.74.0` | Com `react-native-svg` `15.16.0` |

> **Atenção ao trabalhar no Mobile:** Como o Expo (`~58`) e o React Native (`0.88`) avançam com breaking changes frequentes, consulte sempre `mobile/package.json` e [`mobile/AGENTS.md`](mobile/AGENTS.md) antes de usar módulos Expo/RN ou instalar pacotes (`npx expo install`).

---

## 3. Estrutura do Monorepo (Opção A)

O frontend legado em HTML/JS vanilla (`frontend/`) foi substituído por uma arquitetura modular com contratos TypeScript compartilhados:

```text
ProjetoBarber/
├── backend/                  # API REST Java 21 + Spring Boot 4.1.1 + Flyway + PostgreSQL 16
│   ├── src/main/java/dev/vitor/barbearia/ProjetoBarber/
│   │   ├── agendamento/      # Agendamento, BarbeiroAgendamentoController, ClienteFidelidadeController, Mapper, Events
│   │   ├── auth/             # Login, registro, refresh, logout (revogação), alteração de senha
│   │   ├── barbeiro/         # Catálogo público/gestor e bloqueios de agenda (BloqueioAgenda)
│   │   ├── cliente/          # CRUD e proteção IDOR/BOLA (desacoplado de agendamento/histórico)
│   │   ├── config/           # CORS (allowlist estrita), Async (MDC), OpenAPI, CorrelationIdFilter, DataInitializer
│   │   ├── exceptions/       # GlobalExceptionHandler (RFC 7807 ProblemDetail)
│   │   ├── fidelidade/       # FidelidadePolicy e FidelidadeClienteDTO (política de selos/recompensa)
│   │   ├── gestor/           # Dashboard, relatório por período, comissão, criação de barbeiros
│   │   ├── historico/        # AtendimentoHistorico imutável (snapshot financeiro/fiscal) e FormaPagamento
│   │   ├── security/         # SecurityConfigurations, SecurityFilter, TokenService, RateLimitingFilter, RequestSizeLimitFilter
│   │   ├── servico/          # Catálogo de serviços
│   │   └── usuario/          # UsuarioModel (UserDetails + tokenVersion), Roles e SecurityUtils
│   ├── src/main/resources/
│   │   ├── application.properties       # Base comum PostgreSQL + Flyway (sem segredos de produção)
│   │   ├── application-dev.properties   # Perfil dev (PostgreSQL local + Flyway + Swagger + defaults locais)
│   │   ├── application-prod.properties  # Perfil prod (PostgreSQL + Flyway + Swagger off)
│   │   └── db/migration/                # V1 a V15 (SQL PostgreSQL)
│   └── src/test/                        # Suítes JUnit 5 (unitárias + AppSec + integração Testcontainers PostgreSQL 16)
├── shared/                   # Contratos e utilitários compartilhados entre web/ e mobile/
│   ├── types/api.ts          # Interfaces TypeScript espelhando DTOs Java
│   ├── theme/tokens.ts       # Design tokens Dark Luxury (WCAG AA)
│   └── utils/formatters.ts   # Formatadores BRL, datas pt-BR, WhatsApp e parser RFC 7807 sanitizado
├── web/                      # Next.js 15 Standalone + Tailwind v4
│   └── src/app/api/
│       ├── [...path]/route.ts   # Proxy interno endurecido (anti path-traversal, timeout, body limit, no-store)
│       └── health/route.ts      # Healthcheck leve (/api/health)
├── mobile/                   # Expo Router + React Native
├── deploy/caddy/Caddyfile    # Reverse proxy TLS automático (Let's Encrypt), HSTS e saneamento de headers
├── scripts/
│   ├── backup-postgres.sh    # Dump pg_dump comprimido/verificado (+ suporte 'age') em /var/backups/projetobarber
│   ├── restore-postgres.sh   # Restauração controlada com verificação SHA-256
│   └── setup-firewall.sh     # Firewall UFW como código (somente 22/limit, 80 e 443)
├── docs/RELEASE-CHECKLIST.md # Checklist de segurança e confiabilidade pré-deploy
├── .github/workflows/
│   ├── ci.yml                # Backend, Web, Mobile, npm audit, Gitleaks, Hadolint e Trivy
│   └── codeql.yml            # SAST CodeQL (Java e JS/TS)
├── .github/dependabot.yml    # Apenas alertas/PRs de segurança (open-pull-requests-limit: 0 para version updates)
├── .gitleaks.toml / .pre-commit-config.yaml
├── docker-compose.yml        # Orquestração hardened (Caddy único na borda + redes internas)
├── docker-compose.dev.yml    # Override local (bind 127.0.0.1 sem Caddy)
├── SECURITY.md               # Diretrizes de segurança e runbook de rotação de segredos
└── RELATORIO-LGPD.md         # Auditoria LGPD (itens P0 já remediados; P1-P3 documentados)
```

---

## 4. Regras Arquiteturais e de Segurança (Não Regredir)

### Segurança, Autenticação & LGPD (`P0` e AppSec Hardening implementados)
1. **Isolamento de Infraestrutura & Borda TLS:**
   - Em produção (`docker-compose.yml`), **somente o `caddy`** publica portas (`80`/`443`). `postgres`, `backend` e `web` ficam em redes internas (`db_net`, `app_net`, `edge_net`), com `read_only: true`, `cap_drop: [ALL]`, `no-new-privileges:true` e limites de CPU/memória/PIDs.
   - `web/src/app/api/[...path]/route.ts` valida segmentos contra path traversal, força `redirect: 'manual'`, timeout (`15s`), limite de corpo (`128KB`) e `Cache-Control: no-store, private`.
2. **Minimização de dados públicos de barbeiros & catálogo:**
   - `GET /api/barbeiros` e `GET /api/barbeiros/{id}` retornam **apenas** `BarbeiroPublicoResponseDTO` (`id`, `nome`, `ativo`, horários de expediente/pausa) e ocultam registros inativos (`404`) para não-gestores (mesma regra em `GET /api/servicos/{id}`).
   - A listagem completa (`BarbeiroResponseDTO`) existe exclusivamente em `GET /api/gestor/barbeiros` (`ROLE_GESTOR`).
3. **Cadastro de Barbeiros unificado:**
   - `POST /api/barbeiros` foi removido de `BarbeiroController`. Barbeiros são criados exclusivamente via `POST /api/gestor/barbeiros` (`GestorDashboardController` / `GestorBarbeiroService`), criando `BarbeiroModel` + `UsuarioModel` (`ROLE_BARBEIRO`) juntos.
4. **Fail-Fast de Segredos e Credenciais:**
   - `TokenService` exige `JWT_SECRET` não vazio e com no mínimo **32 bytes (256 bits)** e fixa algoritmo `HS256`.
   - `DataInitializer` rejeita inicialização em perfil `prod` se `DATABASE_URL` não for PostgreSQL, se `DB_PASSWORD`, `JWT_SECRET` ou `GESTOR_SENHA` estiverem vazios/fracos/na denylist SHA-256, se `INTERNAL_PROXY_SECRET` (< 32 bytes quando `trust-forwarded-headers=true`) estiver ausente ou se `CORS_ALLOWED_ORIGINS` estiver vazio, usar `*`, `localhost` ou `http://`.
5. **Swagger/OpenAPI, Actuator & Headers:**
   - Swagger (`SWAGGER_ENABLED`) vem desabilitado por padrão fora de `dev`; quando ativado em `prod`, é restrito a `ROLE_GESTOR`. `/actuator/info` exige `ROLE_GESTOR` e detalhes de `/actuator/health` exigem `ROLE_GESTOR`.
   - Headers de segurança (`CSP`, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Permissions-Policy`, `Cache-Control: no-store`) são aplicados no Caddy, Next.js e Spring Security.
6. **Rate Limiting, Proxy Confiável & Limite de Payload:**
   - `server.forward-headers-strategy=none` impede bypass de `RateLimitingFilter` via `RemoteIpValve`.
   - `RateLimitingFilter` (com mapa limitado contra OOM) só confia em `X-Forwarded-For` / `X-Real-IP` quando a requisição vem de rede privada/loopback **e** apresenta `X-Internal-Proxy-Secret` válido.
   - `RequestSizeLimitFilter` limita qualquer corpo HTTP (incluindo JSON e chunked) a `64KB` (`HTTP 413` RFC 7807).
7. **RBAC, IDOR/BOLA, Normalização de E-mail & Revogação Imediata:**
   - Roles: `ROLE_GESTOR`, `ROLE_BARBEIRO`, `ROLE_CLIENTE`.
   - E-mails são normalizados (`SecurityUtils.normalizeEmail`) com índices únicos `LOWER(email)` (V11) para impedir colisão case-variant.
   - `SecurityFilter` valida `ativo` (usuário + perfil vinculado) e `payload.tokenVersion() == usuario.getTokenVersionSeguro()` a cada requisição. `POST /api/auth/logout` e alteração de senha incrementam `token_version` revogando tokens imediatamente.
8. **Agendamento Exige Login & Reserva Avulsa Restrita à Equipe:**
   - Usuários comuns (`ROLE_CLIENTE`) **precisam** estar autenticados e só podem agendar para a própria conta (não podem enviar `nomeNaoUsuario` nem agendar sem login).
   - Apenas `ROLE_BARBEIRO` e `ROLE_GESTOR` podem criar reservas avulsas informando `nomeNaoUsuario` em `POST /api/agendamentos`.

### Persistência, Domínio & Performance
- **Open-In-View desabilitado (`spring.jpa.open-in-view=false`) em `dev`, `prod` e testes:** Sempre use `@EntityGraph` ou inicialização explícita dentro da transação quando relacionamentos `@ManyToOne(fetch = LAZY)` forem acessados no Controller/Mapper fora da transação (ex.: `AgendamentoRepository.findById`, `BloqueioAgendaRepository` e `AgendamentoService.inicializarRelacionamentos`).
- **Paginação Estável (`VIA_DTO`) & Relógio Injetável (`Clock`):** `ProjetoBarberApplication` declara `@EnableSpringDataWebSupport(pageSerializationMode = VIA_DTO)` (espelhado em `PageResponse<T>` no `shared/types/api.ts`) e o bean `Clock` (`America/Sao_Paulo`) é injetado em `AgendamentoService`, `BloqueioAgendaService`, `GestorDashboardService`, `TokenService` e `GlobalExceptionHandler`. Os filtros de segurança (`RequestSizeLimitFilter`, `RateLimitingFilter`, `SecurityFilter`) têm auto-registro servlet desabilitado via `FilterRegistrationBean`.
- **Prevenção de N+1 & Agregações Direto no SQL:** Listagens paginadas usam `AgendamentoService.enriquecerPaginaComIndicadores` em lote; múltiplos serviços são carregados via `ServicoService.buscarPorIds` (`findAllById`); relatórios/comissões usam `totalizarPorDia`, `totalizarPorServicoDoBarbeiro` e `buscarNomeBarbeiroNoHistorico` direto no SQL com índices dedicados (V11/V13).
- **Intervalos Semiabertos no PostgreSQL:** Consultas por período/dia em `AgendamentoRepository` e `AtendimentoHistoricoRepository` devem usar intervalo semiaberto (`>= :inicio AND < :fimExclusivo`, nunca `minusNanos(1)` + `BETWEEN`, pois `TIMESTAMP` no PostgreSQL possui precisão de 6 casas/microssegundos e `.999999999` arredonda para `00:00:00` do dia seguinte).
- **Modelos Lombok:** Evite `@Data` em entidades JPA (risco de `LazyInitializationException` e vazamento de senha em `toString()`). Use `@Getter` e `@Setter` (ex.: `UsuarioModel`, `ServicoModel`, `BloqueioAgendaModel`).
- **Concorrência Completa (`@Version` + Locks com Timeout 5000ms) & Proteção Anti-DoS na Agenda:** `AgendamentoModel` possui `@Version` (V14); `AgendamentoService` e `BloqueioAgendaService` adquirem `BarbeiroRepository.findByIdWithLock` e `AgendamentoRepository.findByIdWithLock` (com `jakarta.persistence.lock.timeout=5000` e sem outer join para compatibilidade com PostgreSQL `FOR UPDATE`). Conflitos de concorrência otimista/pessimista retornam `HTTP 409 Conflict`. `calcularHorariosDisponiveis` usa `LocalDateTime` no loop (sem wrap-around de meia-noite), exige barbeiro ativo e deduplica/limita `servicoIds` (máx. `MAX_SERVICOS_POR_AGENDAMENTO = 10`).
- **Histórico Imutável & Fidelidade:** Concluir um agendamento grava um snapshot permanente em `AtendimentoHistoricoModel` (preservando dados fiscais/comissões e o flag `descontoFidelidadeAplicado`, V12). `FidelidadePolicy` marca elegibilidade exclusivamente quando `selosNoCiclo == META_SELOS_FIDELIDADE - 1` (próxima visita é a 10ª do ciclo), reiniciando com `faltamParaRecompensa = 10` e `proximaVisitaComRecompensa = false` ao completar a 10ª.
- **Comissões, Pausa Opcional & Normalização de Cadastro:** `GestorDashboardService.calcularComissaoBarbeiro` soma diretamente `porServico[].comissaoCalculada` para evitar divergências de centavos entre total e detalhamento. `BarbeiroService`/`BarbeiroModel` aceitam pausa `null/null` (barbeiro sem pausa) quando informada explicitamente. Todos os serviços normalizam e-mails (`.trim().toLowerCase(Locale.ROOT)`) com índices funcionais `LOWER(email)` (V11) e sincronizam `UsuarioModel.nome` mesmo sem alteração de e-mail.
- **Fronteiras de Pacotes (DAG Estrito — Zero Ciclos):** O grafo de dependências entre pacotes Java deve permanecer acíclico: `fidelidade/`, `historico/`, `usuario/` e `agendamento.event/` são folhas sem dependências internas. `barbeiro/` e `cliente/` **não** devem importar `agendamento/` nem `historico/`; rotas operacionais de agenda do barbeiro (`/api/barbeiro` exceto `/bloqueios`) e consulta de fidelidade do cliente (`/api/clientes/me/fidelidade`) residem em `agendamento/` (`BarbeiroAgendamentoController` e `ClienteFidelidadeController`).
- **Autorização & Transações Únicas em Services:** Use [`SecurityUtils.isGestor(UserDetails)`](backend/src/main/java/dev/vitor/barbearia/ProjetoBarber/usuario/SecurityUtils.java) para verificar `ROLE_GESTOR` (evite duplicar stream de `getAuthorities()` em controllers). Regras de titularidade (ex.: `ClienteService.buscarPorIdAutorizado` e `ClienteService.atualizar(id, dto, userDetails)`) devem executar na mesma transação do serviço. Reutilize os `*Mapper` dedicados (`BarbeiroMapper`, `ClienteMapper`, `ServicoMapper`, `AgendamentoMapper`) em vez de instanciar DTOs manualmente nos serviços.
- **Erros Padronizados & Semântica HTTP (RFC 7807):** `GlobalExceptionHandler` estende `ResponseEntityExceptionHandler` e retorna **RFC 7807 (`ProblemDetail`)** enriquecido com `timestamp`, `message` e `correlationId` para todas as exceções padrão Spring MVC, validações (`ObjectError`/`FieldError`/`ConstraintViolationException`/`HandlerMethodValidationException`), conflitos semânticos (`ConflictException` -> `409 Conflict` para e-mail duplicado, conflito de horário/bloqueio/limite diário e transições inválidas de estado), integridade/concorrência (`409`), `ResourceNotFoundException` (`404` em todos os `buscarPorId`, ocultando inativos para não-gestores), `401` (`AuthenticationEntryPoint` e `SecurityFilter`) e `403` (`AccessDeniedHandler`).
- **Paginação Consistente, Allowlist de Sort & Idempotência:** Todos os endpoints paginados (incluindo `GET /api/barbeiro/bloqueios`) validam `?sort=` via `PageableSortValidator` (allowlist por recurso, retornando `400` RFC 7807 para campos inválidos ou sensíveis). `POST /api/agendamentos` aceita cabeçalho opcional `Idempotency-Key` (hash SHA-256 escopado por conta em `agendamento.idempotency_key`, V15, repassado pelo proxy Next.js e liberado no CORS) para retries seguros em redes instáveis. Rotas permanecem em `/api/...` no MVP; versionamento `/api/v1/...` planejado apenas antes da publicação do app nas lojas caso haja quebra de contrato.

### Contratos Compartilhados (`shared/`)
- Qualquer alteração em DTOs Java que impacte requests/responses deve ser refletida em [`shared/types/api.ts`](shared/types/api.ts) e verificada em `web/` e `mobile/`.
- A página web (`web/`) consome o backend via `/api/...` (proxy Next.js), nunca acoplando URLs hardcoded do backend no cliente browser.

---

## 5. Comandos Úteis de Desenvolvimento, Build e Validação

### Backend (executar em `backend/`)
- **Rodar testes (49 testes JUnit 5 contra PostgreSQL 16 via Testcontainers / Docker):**
  - Windows PowerShell: `.\mvnw.cmd test`
  - Linux/macOS/CI: `./mvnw test -B`
- **Rodar API em modo desenvolvimento (`dev` — requer PostgreSQL local em `localhost:5432/barber_db`):**
  - Subir banco via Docker na raiz: `docker compose up -d postgres`
  - Iniciar backend: `.\mvnw.cmd spring-boot:run` (ou `./mvnw spring-boot:run`)

### Web (executar em `web/`)
- **Instalar dependências:** `npm ci` (ou `npm install`)
- **Desenvolvimento:** `npm run dev` (porta `3000`, proxy para `BACKEND_URL` ou `http://127.0.0.1:8080`)
- **Validação estática:** `npm run typecheck` (`tsc --noEmit`) e `npm run lint` (`next lint`)
- **Build de produção:** `npm run build`

### Mobile (executar em `mobile/`)
- **Instalar dependências compatíveis com o SDK:** `npx expo install <pacote>`
- **Iniciar dev server:** `npx expo start`
- **Validação estática:** `npx tsc --noEmit` e `npx expo lint`

### Infraestrutura Docker (executar na raiz)
- **Subir stack completa (PostgreSQL 16 + Backend + Web):**
  ```bash
  cp .env.example .env   # preencher DB_PASSWORD, JWT_SECRET, GESTOR_SENHA e CORS_ALLOWED_ORIGINS
  docker compose up -d --build
  ```
- **Backup PostgreSQL (VPS):** `scripts/backup-postgres.sh`

---

## 6. Convenções de Git & Qualidade

- **Commits:** Seguir estritamente **Conventional Commits** (`feat(...)`, `fix(...)`, `sec(...)`, `refactor(...)`, `test(...)`, `ci(...)`, `chore(...)`, `docs(...)`).
- **Checklist antes de finalizar qualquer tarefa:**
  1. Se alterou backend Java -> rodar `.\mvnw.cmd test` (`./mvnw test -B`) e confirmar 100% de aprovação.
  2. Se alterou `shared/`, `web/` ou `mobile/` -> rodar typecheck (`npx tsc --noEmit`) e lint nos pacotes afetados.
  3. Se alterou versões, estrutura, variáveis de ambiente ou contratos críticos -> atualizar este `AGENTS.md` e o `.env.example` / `README.md` correspondentes.
