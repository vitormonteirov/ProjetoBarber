# AGENTS.md — Contexto e Diretrizes do Projeto Tenório's Barber (`ProjetoBarber`)

> **Regra de Manutenção Contínua:** Este arquivo reflete o estado real do repositório. Sempre que houver alterações de **versões de linguagem, frameworks, bibliotecas principais, imagens Docker, estrutura de pastas, endpoints públicos/privados ou regras arquiteturais** que possam tornar estas instruções imprecisas ou prejudicar a leitura/geração de código, **atualize este `AGENTS.md` no mesmo ciclo de alterações**.

---

## 1. Visão Geral do Projeto

- **Produto:** Sistema fullstack single-tenant para a **Tenório's Barbearia** (agendamentos online, fila de atendimento, caixa/histórico imutável, cálculo de comissões, bloqueios de agenda, programa de fidelidade e gestão de equipe/serviços).
- **Idioma de UI, domínio e comunicação:** Português do Brasil (`pt-BR`), fuso horário padrão `America/Sao_Paulo` e moeda BRL (`R$`).
- **Deploy alvo:** VPS via **Docker Compose** (`caddy:2.11.9-alpine` TLS proxy + `postgres:16.16-alpine` + `backend` Java 21 + `web` Next.js Standalone) em redes segmentadas (`edge_net`, `app_net`, `db_net`).

---

## 2. Matriz de Versões Atuais (Referência Obrigatória)

*Última conferência com os manifestos do projeto:* `pom.xml`, `web/package.json`, `mobile/package.json`, `Dockerfiles` e `docker-compose.yml`.

### Backend (`backend/pom.xml`, `backend/Dockerfile`, `.mvn/wrapper/maven-wrapper.properties`)
| Componente | Versão Atual | Observações |
| :--- | :--- | :--- |
| **Java (JDK/JRE)** | `21` (`eclipse-temurin:21.0.13.1_2-*-alpine`) | `MaxRAMPercentage=60` (folga de memória nativa no `mem_limit: 768m`), Virtual Threads habilitadas (`spring.threads.virtual.enabled=true`), `exec` PID 1 e `app.jar` somente leitura |
| **Spring Boot** | `4.1.4` | Não fazer downgrade sem necessidade; resolvido via Maven Central |
| **Apache Maven (Wrapper)** | `3.9.16` (`wrapperVersion=3.3.4`) | `distributionType=only-script` — usar `./mvnw` / `.\mvnw.cmd` |
| **Apache Tomcat** | `11.0.30` | Gerenciado pelo Spring Boot (sem override; não fixar versão abaixo da do BOM); `server.forward-headers-strategy=none` |
| **Logback** | `1.6.10` | Overridden via `<logback.version>` |
| **Jackson BOM** | `3.1.10` (Jackson 2: `2.21.10`, usado pelo JJWT) | Overridden via `<jackson-bom.version>` e `<jackson-2-bom.version>` |
| **Dependências de teste fixadas** | `commons-codec` `1.23.0`, `objenesis` `3.6`, `org.json` `20261213` | Correções de segurança; `org.json` substitui `android-json` (excluída, sem correção) |
| **JJWT (`io.jsonwebtoken`)** | `0.12.7` | `jjwt-api`, `jjwt-impl`, `jjwt-jackson`; algoritmo fixado em `HS256` com `jti` e `tv` (`tokenVersion`); descompressão desativada no parser (`zip().clear()`, CVE-2026-142242 sem versão corrigida) — não remover |
| **Springdoc OpenAPI UI** | `3.2.1` | Compatível com Spring Boot 4.1; desabilitado por padrão em `prod` |
| **PostgreSQL Driver / DB** | `postgresql` (runtime) / `postgres:16.16-alpine` | Todos os perfis (`dev`, `prod` e testes) utilizam PostgreSQL + Flyway (`ddl-auto=validate`) |
| **Testcontainers** | `2.0.5` (`testcontainers-postgresql`, `spring-boot-testcontainers`) | Suítes de integração executam contra `postgres:16-alpine` real via Docker |
| **ArchUnit** | `1.4.1` (`archunit-junit5`, test) | `ArquiteturaPacotesTest` garante no CI o grafo de pacotes acíclico e as folhas do DAG |
| **Micrometer Prometheus** | gerenciado pelo Spring Boot (`micrometer-registry-prometheus`, runtime) | `/actuator/prometheus` só de redes internas Docker/loopback; `build-info` preenche `/actuator/info` |

### Web (`web/package.json`, `web/Dockerfile`)
| Componente | Versão Atual | Observações |
| :--- | :--- | :--- |
| **Node.js (Docker)** | `22.23.5-alpine` | Multi-stage build com `output: 'standalone'`, usuário não-root, `/app` somente leitura e healthcheck em `/api/health` |
| **Next.js** | `^15.1.0` | App Router + Route Handler proxy endurecido em `web/src/app/api/[...path]/route.ts`, `error.tsx` e `not-found.tsx` |
| **React / React DOM** | `^19.0.0` | Tipos `@types/react` e `@types/react-dom` `^19.0.0` |
| **TypeScript** | `^5.7.2` | `strict: true`, path alias `@/*` e `@shared/*` (`../shared/*`) |
| **Tailwind CSS** | `^4.0.0` | Com `@tailwindcss/postcss` `^4.0.0` |
| **TanStack React Query** | `^5.62.0` | Cache assíncrono (sem retry em 4xx; limpo em logout/401/troca de conta) |
| **Lucide React** | `^0.468.0` | Ícones |
| **Plus Jakarta Sans** | arquivo local (`web/src/app/fonts/`, licença OFL) | Via `next/font/local`; não voltar para `next/font/google` (o build dependeria do Google) |
| **ESLint** | `^9.16.0` | `eslint-config-next` `^15.1.0` |
| **Vitest** | `^5` (+ `jsdom` `^27`, `@testing-library/react` `^16`; config em `vitest.config.mts` com JSX via Oxc) | `npm test` — testes unitários e de componentes (rodam no CI) |

### Mobile (`mobile/package.json`)
| Componente | Versão Atual | Observações |
| :--- | :--- | :--- |
| **Expo SDK** | `~58.0.26` | Ler sempre [`mobile/AGENTS.md`](mobile/AGENTS.md) antes de editar APIs Expo |
| **Expo Router** | `~58.0.32` | Rotas tipadas em `mobile/app/` |
| **React Native** | `0.88.1` | `react` `19.3.0`; `android.allowBackup: false`; HTTPS obrigatório em `!__DEV__` |
| **TypeScript** | `~6.0.3` | Path alias `@/*` e `@shared/*` (`../shared/*`) |
| **ESLint** | `^9.0.0` | `eslint-config-expo` `~58.0.4` (`mobile/eslint.config.js`); `npm run lint` roda no CI |
| **TanStack React Query** | `^5.108.0` | Estado assíncrono |
| **Lucide React Native** | `^1.74.0` | Com `react-native-svg` `15.16.0` |

> **Atenção ao trabalhar no Mobile:** Como o Expo (`~58`) e o React Native (`0.88`) avançam com breaking changes frequentes, consulte sempre `mobile/package.json` e [`mobile/AGENTS.md`](mobile/AGENTS.md) antes de usar módulos Expo/RN ou instalar pacotes (`npx expo install`).

---

## 3. Estrutura do Monorepo (Opção A)

O frontend legado em HTML/JS vanilla (`frontend/`) foi substituído por uma arquitetura modular com contratos TypeScript compartilhados:

```text
ProjetoBarber/
├── backend/                  # API REST Java 21 + Spring Boot 4.1.4 + Flyway + PostgreSQL 16
│   ├── src/main/java/dev/vitor/barbearia/ProjetoBarber/
│   │   ├── agendamento/      # Agendamento, BarbeiroAgendamentoController, ClienteFidelidadeController (/me/exportar), DesativacaoAgendamentoListener, ConflitoAgendaBarbeiroCheckerImpl
│   │   ├── auth/             # Login (lockout), registro, refresh com rotação, logout (revogação), alteração de senha e ExclusaoContaService (orquestra a autoexclusão LGPD)
│   │   ├── barbeiro/         # Catálogo público/gestor, bloqueios de agenda (BloqueioAgenda) e eventos de desativação
│   │   ├── cliente/          # CRUD, busca (?busca=), GET /api/clientes/me e proteção IDOR/BOLA
│   │   ├── config/           # TimeConfig (ZONE_BRASILIA, bean Clock, VIA_DTO, @EnableScheduling), CORS (allowlist estrita), Async (virtual threads + MDC), OpenAPI, CorrelationIdFilter, DataInitializer
│   │   ├── exceptions/       # GlobalExceptionHandler (RFC 7807 ProblemDetail)
│   │   ├── expediente/       # Expediente semanal por barbeiro e feriados (porta AgendamentosAtivosConsulta, impl. em agendamento/)
│   │   ├── fidelidade/       # FidelidadePolicy e FidelidadeClienteDTO (política de selos/recompensa)
│   │   ├── gestor/           # Dashboard, relatório por período (máx. 366 dias), comissão, criação de barbeiros
│   │   ├── historico/        # AtendimentoHistorico imutável (snapshot financeiro/fiscal) e FormaPagamento
│   │   ├── notificacao/      # EmailService (SMTP opcional; log de conteúdo restrito estritamente a dev)
│   │   ├── security/         # SecurityConfigurations, SecurityFilter, TokenService, RateLimitingFilter, RequestSizeLimitFilter, LoginAttemptService, SenhaPolicyValidator, ProblemDetailResponseWriter, SessaoUsuarioRepository (1 query por requisição), RotacaoSessaoRegistry
│   │   ├── senha/            # Recuperação/redefinição de senha (retry com backoff + TokenRedefinicaoCleanupJob diário)
│   │   ├── servico/          # Catálogo de serviços
│   │   └── usuario/          # UsuarioModel (UserDetails + tokenVersion), Roles e SecurityUtils
│   ├── src/main/resources/
│   │   ├── application.properties       # Base comum PostgreSQL + HikariCP (max=15) + Flyway + timezone America/Sao_Paulo
│   │   ├── application-dev.properties   # Perfil dev (PostgreSQL local + Flyway + Swagger + defaults locais)
│   │   ├── application-prod.properties  # Perfil prod (PostgreSQL + Flyway + Swagger off)
│   │   └── db/migration/                # V1 a V19 (SQL PostgreSQL com CHECK constraints de domínio)
│   └── src/test/                        # Suítes JUnit 5 (unitárias + AppSec + MediumHardening + integração Testcontainers PostgreSQL 16)
├── shared/                   # Contratos e utilitários compartilhados entre web/ e mobile/
│   ├── types/api.ts          # Interfaces TypeScript espelhando DTOs Java (incluindo DadosTitularLgpdDTO)
│   ├── theme/tokens.ts       # Design tokens Dark Luxury (WCAG AA)
│   └── utils/               # login.ts (espera de login) e formatters.ts: formatadores BRL, datas em America/Sao_Paulo, WhatsApp, generateIdempotencyKey e parser RFC 7807
├── web/                      # Next.js 15 Standalone + Tailwind v4
│   └── src/app/
│       ├── error.tsx / not-found.tsx  # Error Boundary global e página 404 estilizada
│       └── api/
│           ├── [...path]/route.ts     # Proxy interno endurecido (anti path-traversal, timeout, body limit, no-store)
│           └── health/route.ts        # Liveness leve (/api/health: Docker); health/ready/route.ts = readiness profundo (backend + PostgreSQL, cache 10s) p/ UptimeRobot e Navbar
├── mobile/                   # Expo Router + React Native (rotas em mobile/app/)
├── deploy/caddy/Caddyfile    # Reverse proxy TLS automático (Let's Encrypt), HSTS, access log JSON sem credenciais e IP real via trusted_proxies (CADDY_TRUSTED_PROXIES p/ Cloudflare)
├── scripts/
│   ├── backup-postgres.sh    # Dump pg_dump comprimido/verificado (+ suporte 'age') em /var/backups/projetobarber
│   ├── restore-postgres.sh   # Restauração controlada com verificação SHA-256
│   └── setup-firewall.sh     # Firewall UFW como código (22/limit, 80, 443 + aviso Docker vs UFW)
├── docs/
│   ├── RELEASE-CHECKLIST.md  # Checklist de segurança e confiabilidade pré-deploy
│   └── RUNBOOK.md            # Runbook operacional (deploy, rollback, correlationId, rotação de segredos)
├── .github/workflows/
│   ├── ci.yml                # Backend, Web, Mobile, npm audit, Gitleaks, ShellCheck, Hadolint, Trivy (com cron semanal)
│   └── codeql.yml            # SAST CodeQL (Java e JS/TS)
├── .github/dependabot.yml    # Apenas alertas/PRs de segurança (open-pull-requests-limit: 0 para version updates)
├── .gitleaks.toml / .pre-commit-config.yaml
├── docker-compose.yml          # Orquestração hardened (Caddy único na borda + redes internas)
├── docker-compose.dev.yml      # Override local (bind 127.0.0.1 sem Caddy)
├── docker-compose.local-db.yml # PostgreSQL 16 isolado em 127.0.0.1:5432 para dev rápido (sem .env prod)
├── docker-compose.mail.yml     # Override opcional para saída SMTP do backend
├── SECURITY.md                 # Diretrizes de segurança e runbook de rotação de segredos
└── RELATORIO-LGPD.md           # Auditoria LGPD (itens P0 já remediados; exportação/autoexclusão implementadas)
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
   - `DataInitializer` rejeita inicialização em perfil `prod` se `DATABASE_URL` não for PostgreSQL, se `DB_PASSWORD`, `JWT_SECRET` ou `GESTOR_SENHA` estiverem vazios/fracos/na denylist SHA-256, se `INTERNAL_PROXY_SECRET` (< 32 bytes) estiver ausente, se `CORS_ALLOWED_ORIGINS` estiver vazio/só vírgulas/usar `*`/`localhost`/`http://` ou se `APP_BASE_URL` não for HTTPS público.
5. **Swagger/OpenAPI, Actuator & Headers:**
   - Swagger (`SWAGGER_ENABLED`) vem desabilitado por padrão fora de `dev`; quando ativado em `prod`, é restrito a `ROLE_GESTOR`. `/actuator/info` exige `ROLE_GESTOR` e detalhes de `/actuator/health` exigem `ROLE_GESTOR`.
   - Headers de segurança (`CSP`, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Permissions-Policy`, `Cache-Control: no-store`) são aplicados no Caddy, Next.js e Spring Security.
   - **CSP do Web sem `'unsafe-inline'` em `script-src`:** `web/src/middleware.ts` gera um nonce por requisição (`'nonce-…' 'strict-dynamic'`) e `app/layout.tsx` usa `export const dynamic = 'force-dynamic'` para o Next.js aplicar o nonce. **Não** reintroduzir `'unsafe-inline'` em `script-src` nem páginas estáticas sem nonce (o token de sessão vive no `sessionStorage`). Respostas `/api/*` recebem `default-src 'none'`.
   - `/actuator/prometheus` só responde a IPs de rede interna/loopback (Caddy bloqueia `/actuator/*` e o proxy Next só encaminha `/api/**`). Métricas de negócio `barber_*` via `Metrics.globalRegistry` (ver `docs/RUNBOOK.md` §7).
   - **IP real do cliente:** o Caddy é a única fonte (`X-Real-IP {client_ip}`); atrás da Cloudflare, configure `CADDY_TRUSTED_PROXIES` com as faixas oficiais. O Next.js não lê mais `CF-Connecting-IP` (a antiga flag `TRUST_CLOUDFLARE_HEADERS` foi removida).
6. **Rate Limiting, Lockout por Conta, Política de Senha & Limite de Payload:**
   - `server.forward-headers-strategy=none` impede bypass de `RateLimitingFilter` via `RemoteIpValve`.
   - `RateLimitingFilter` aplica a cota estrita (`RATE_LIMIT_AUTH_PER_MINUTE`) só às rotas de credencial (`login`, `registrar`, `esqueci-senha`, `redefinir-senha`, `alterar-senha`, `excluir-conta`); `/api/auth/refresh` e `/logout` usam a cota geral e preflight `OPTIONS` não conta (vários aparelhos atrás do mesmo NAT).
   - `RateLimitingFilter` (com mapa limitado contra OOM) só confia em `X-Forwarded-For` / `X-Real-IP` quando a requisição vem de rede privada/loopback **e** apresenta `X-Internal-Proxy-Secret` válido.
   - `LoginAttemptService` aplica **espera progressiva** por conta a partir da 5ª tentativa sem sucesso (30s, 1min, 5min e depois 15min; `HTTP 429` via `LoginEmEsperaException`, com `Retry-After` e `retryAfterSeconds`), complementando o rate limit por IP. O contador **não** zera ao fim da espera: só com login bem-sucedido, redefinição de senha por link (`RedefinicaoSenhaService` chama `limparTentativas` após o commit) ou 2h sem tentativas. A resposta é idêntica para e-mails sem cadastro. Web e mobile usam `shared/utils/login.ts` para mostrar a espera e destacar "Esqueci minha senha" a partir do 3º erro. A tentativa é reservada atomicamente **antes** do BCrypt (`reservarTentativa`), então logins simultâneos não furam o limite. Ao atingir o limite do mapa, **nunca** descarta bloqueios vigentes (só contadores sem bloqueio, começando pelos que não chegaram à espera).
   - `SenhaPolicyValidator` exige mínimo de 8 caracteres, máximo de 72 bytes UTF-8 (limite real do BCrypt), bloqueia senhas triviais/repetitivas e é aplicado fora de transações de banco (`TransactionTemplate`) para não segurar conexões JDBC durante o hashing BCrypt.
   - `RequestSizeLimitFilter` limita qualquer corpo HTTP (incluindo JSON e chunked) a `64KB` (`HTTP 413` RFC 7807). Todas as respostas de erro em filtros/handlers de segurança são serializadas via `ProblemDetailResponseWriter` (Jackson 3 + `Clock` + `correlationId`).
7. **RBAC, IDOR/BOLA, LGPD, Normalização de E-mail & Revogação Imediata:**
   - Roles: `ROLE_GESTOR`, `ROLE_BARBEIRO`, `ROLE_CLIENTE`.
   - E-mails são normalizados (`SecurityUtils.normalizeEmail`) com índices únicos `LOWER(email)` (V11) para impedir colisão case-variant.
   - `SecurityFilter` valida `ativo` (usuário + perfil vinculado) e `payload.tokenVersion() == usuario.getTokenVersionSeguro()` a cada requisição, numa **única query** (`SessaoUsuarioRepository.carregarSessao`). **Não** adicionar cache a essa consulta: a revogação precisa valer na requisição seguinte. `POST /api/auth/logout` e alteração de senha incrementam `token_version` revogando tokens imediatamente.
   - **Rotação no refresh:** `POST /api/auth/refresh` registra o `jti` em `RotacaoSessaoRegistry`; o token antigo deixa de ser aceito após 60s de tolerância (abas duplicadas) e um segundo refresh com ele fora da tolerância, vindo de **outro** dispositivo (hash SHA-256 de IP real + User-Agent, sem dado em claro), revoga todas as sessões da conta (detecção de reuso); vindo do **mesmo** dispositivo (aba duplicada/restaurada, retry tardio) recusa só aquele token com `401`. O registro é limitado (descarta os 10% mais antigos ao encher). Por isso o `SecurityFilter` barra o token substituído em todas as rotas **exceto** `POST /api/auth/refresh`, onde o `AuthController` precisa recebê-lo para detectar o reuso. Estado em memória — válido para 1 instância do backend.
   - Clientes autenticados dispõem de `GET /api/clientes/me`, `GET /api/clientes/me/exportar` (portabilidade LGPD Art. 18, II e V) — o histórico exportado usa `DadosTitularLgpdDTO.AtendimentoTitularDTO` e **nunca** o DTO do painel do gestor (sem comissão do barbeiro nem `concluidoPor`) e autoexclusão/anonimização (`auth/ExclusaoContaService`).
8. **Agendamento Exige Login, Balcão Colaborativo & Auditoria:**
   - Usuários comuns (`ROLE_CLIENTE`) **precisam** estar autenticados e só podem agendar para a própria conta (não podem enviar `nomeNaoUsuario` nem agendar sem login).
   - Apenas `ROLE_BARBEIRO` e `ROLE_GESTOR` podem criar reservas avulsas informando `nomeNaoUsuario` em `POST /api/agendamentos`. Por regra de negócio intencional (balcão colaborativo), `ROLE_BARBEIRO` pode agendar na agenda de outro profissional, registrando trilha `[AUDITORIA BALCAO]`. Divergência entre `valorPago` e `valorTabela` na baixa de caixa registra trilha `[AUDITORIA CAIXA]` (exceto o desconto de fidelidade legítimo, com valor pago menor que a tabela).

### Persistência, Domínio & Performance
- **Open-In-View desabilitado (`spring.jpa.open-in-view=false`) em `dev`, `prod` e testes:** Sempre use `@EntityGraph` ou inicialização explícita dentro da transação quando relacionamentos `@ManyToOne(fetch = LAZY)` forem acessados no Controller/Mapper fora da transação (ex.: `AgendamentoRepository.findById`, `BloqueioAgendaRepository` e `AgendamentoService.inicializarRelacionamentos`).
- **Paginação Estável (`VIA_DTO`), Relógio Injetável (`Clock`), Pool & Agendamento de Limpeza:** `config/TimeConfig` declara `@EnableSpringDataWebSupport(pageSerializationMode = VIA_DTO)` (espelhado em `PageResponse<T>` no `shared/types/api.ts`) e `@EnableScheduling` (`TokenRedefinicaoCleanupJob` limpa tokens expirados >24h e usados >30d às 03:00 BRT). HikariCP calibrado (`maximum-pool-size=15`, `minimum-idle=4`, `connection-timeout=5000`) com `hibernate.jdbc.time_zone=America/Sao_Paulo`. O bean `Clock` e a constante `TimeConfig.ZONE_BRASILIA` (`America/Sao_Paulo`) vivem em `config/TimeConfig` (não mais em `ProjetoBarberApplication`); o `Clock` é injetado nos serviços, filtros e handlers. Os filtros de segurança (`RequestSizeLimitFilter`, `RateLimitingFilter`, `SecurityFilter`) têm auto-registro servlet desabilitado via `FilterRegistrationBean`.
- **Prevenção de N+1 & Agregações Direto no SQL:** Listagens paginadas usam `AgendamentoService.enriquecerPaginaComIndicadores` em lote; múltiplos serviços são carregados via `ServicoService.buscarPorIds` (`findAllById`); relatórios/comissões (limitados a janela máxima de `366` dias) usam `totalizarPorDia`, `totalizarPorServicoDoBarbeiro` e `buscarNomeBarbeiroNoHistorico` direto no SQL com índices dedicados (V11/V13/V19).
- **Intervalos Semiabertos no PostgreSQL & Integridade no Banco:** Consultas por período/dia em `AgendamentoRepository` e `AtendimentoHistoricoRepository` devem usar intervalo semiaberto (`>= :inicio AND < :fimExclusivo`, nunca `minusNanos(1)` + `BETWEEN`). A migration `V19` aplica `CHECK` constraints de domínio diretamente no PostgreSQL e remove o índice redundante `idx_usuario_email`.
- **Modelos Lombok:** Evite `@Data` em entidades JPA (risco de `LazyInitializationException` e vazamento de senha em `toString()`). Use `@Getter` e `@Setter` (ex.: `UsuarioModel`, `ServicoModel`, `BloqueioAgendaModel`).
- **Concorrência Completa (`@Version` + Locks com Timeout 5000ms), Bloqueios & Desativação em Cascata:** `AgendamentoModel` possui `@Version` (V14); ordem de locks canônica **barbeiro → cliente → agendamento** (`agendar` trava o barbeiro e depois revalida o cliente com `ClienteService.bloquearEValidarAtivo`; `alterarHorarioPeloBarbeiroOuGestor` via `findBarbeiroIdById`; `BarbeiroService.excluir` e `ClienteService.excluir` usam `findByIdWithLock`); `AgendamentoService` e `BloqueioAgendaService` adquirem `BarbeiroRepository.findByIdWithLock` e `AgendamentoRepository.findByIdWithLock` (com `jakarta.persistence.lock.timeout=5000` e sem outer join). `BloqueioAgendaService` rejeita bloqueios no passado (`400`), bloqueios sobrepostos (`409`) e bloqueios que colidem com agendamentos `AGENDADO` ainda não encerrados (`409` via DIP `ConflitoAgendaBarbeiroChecker`, checado a partir de `max(início, agora)`). Desativar barbeiro ou cliente publica `BarbeiroDesativadoEvent` / `ClienteDesativadoEvent` cancelando agendamentos futuros `AGENDADO` na mesma transação (`DesativacaoAgendamentoListener`). `DELETE /api/barbeiros/{id}` e `DELETE /api/clientes/{id}` respondem `200` com `DesativacaoResultadoDTO` (lista de clientes a avisar; tipos em `notificacao/`, pacote folha) e o Web exibe a lista com link de WhatsApp (abas Equipe e Clientes do painel do Gestor, via `AvisoCancelamentosDialog`). `PATCH /api/clientes/{id}/reativar` (`ROLE_GESTOR`) reativa cliente e conta `ROLE_CLIENTE` sem reverter `tokenVersion` nem restaurar agendamentos cancelados, e recusa (`409`) cadastros anonimizados por autoexclusão LGPD (e-mail nulo).
- **Histórico Imutável & Fidelidade:** Concluir um agendamento grava um snapshot permanente em `AtendimentoHistoricoModel` (preservando dados fiscais/comissões e o flag `descontoFidelidadeAplicado`, V12). `FidelidadePolicy` marca elegibilidade exclusivamente quando `selosNoCiclo == META_SELOS_FIDELIDADE - 1` (próxima visita é a 10ª do ciclo), reiniciando com `faltamParaRecompensa = 10` e `proximaVisitaComRecompensa = false` ao completar a 10ª.
- **Comissões, Pausa Opcional & Normalização de Cadastro:** `GestorDashboardService.calcularComissaoBarbeiro` soma diretamente `porServico[].comissaoCalculada` para evitar divergências de centavos entre total e detalhamento. `BarbeiroService`/`BarbeiroModel` aceitam pausa `null/null` (barbeiro sem pausa) quando informada explicitamente. Todos os serviços normalizam e-mails (`.trim().toLowerCase(Locale.ROOT)`) com índices funcionais `LOWER(email)` (V11) e sincronizam `UsuarioModel.nome` mesmo sem alteração de e-mail.
- **Fronteiras de Pacotes (DAG Estrito — Zero Ciclos, verificado por `ArquiteturaPacotesTest`/ArchUnit):** O grafo de dependências entre pacotes Java deve permanecer acíclico: `fidelidade/`, `historico/`, `usuario/` e `agendamento.event/` são folhas sem dependências internas. `barbeiro/`, `cliente/` e `expediente/` **não** devem importar `agendamento/` (nem `historico/`, no caso de `barbeiro/`/`cliente/`); interações inversas usam portas DIP (`ConflitoAgendaBarbeiroChecker`, `AgendamentosAtivosConsulta`) ou eventos Spring `BarbeiroDesativadoEvent`/`ClienteDesativadoEvent`. `exceptions/` não importa `security/` (`PayloadTooLargeException` vive em `exceptions/`). Orquestrações que cruzam vários domínios (ex.: `ExclusaoContaService`) ficam em `auth/`; rotas operacionais de agenda do barbeiro (`/api/barbeiro` exceto `/bloqueios`) e consulta/exportação do cliente (`/api/clientes/me/fidelidade` e `/me/exportar`) residem em `agendamento/` (`BarbeiroAgendamentoController` e `ClienteFidelidadeController`).
- **Autorização & Transações Únicas em Services:** Use [`SecurityUtils.isGestor(UserDetails)`](backend/src/main/java/dev/vitor/barbearia/ProjetoBarber/usuario/SecurityUtils.java) para verificar `ROLE_GESTOR` (evite duplicar stream de `getAuthorities()` em controllers). Regras de titularidade (ex.: `ClienteService.buscarPorIdAutorizado` e `ClienteService.atualizar(id, dto, userDetails)`) devem executar na mesma transação do serviço. Reutilize os `*Mapper` dedicados (`BarbeiroMapper`, `ClienteMapper`, `ServicoMapper`, `AgendamentoMapper`) em vez de instanciar DTOs manualmente nos serviços.
- **Erros Padronizados & Semântica HTTP (RFC 7807):** `GlobalExceptionHandler` estende `ResponseEntityExceptionHandler` e retorna **RFC 7807 (`ProblemDetail`)** enriquecido com `timestamp`, `message` e `correlationId` para todas as exceções padrão Spring MVC, validações (`ObjectError`/`FieldError`/`ConstraintViolationException`/`HandlerMethodValidationException`), login em espera (`LoginEmEsperaException` -> `429`), conflitos semânticos (`ConflictException` -> `409 Conflict`), integridade/concorrência (`409`), `ResourceNotFoundException` (`404` em todos os `buscarPorId`, ocultando inativos para não-gestores), `401` (`AuthenticationEntryPoint` e `SecurityFilter`) e `403` (`AccessDeniedHandler`).
- **Paginação Consistente, Allowlist de Sort & Idempotência Estrita:** Todos os endpoints paginados (incluindo `GET /api/barbeiro/bloqueios`) validam `?sort=` via `PageableSortValidator` (allowlist por recurso, retornando `400` RFC 7807 para campos inválidos ou sensíveis). O histórico do gestor sempre desempata por `id` (`GestorDashboardService.comOrdenacaoPadrao`) para paginação estável na exportação CSV. `POST /api/agendamentos` aceita cabeçalho opcional `Idempotency-Key` (hash SHA-256 escopado por conta em `agendamento.idempotency_key`, V15, com fingerprint do payload em `idempotency_payload_hash`, V19 — reutilizar a mesma chave com payload divergente retorna `409 Conflict`).

### Contratos Compartilhados (`shared/`)
- Qualquer alteração em DTOs Java que impacte requests/responses deve ser refletida em [`shared/types/api.ts`](shared/types/api.ts) e verificada em `web/` e `mobile/`.
- A página web (`web/`) consome o backend via `/api/...` (proxy Next.js), nunca acoplando URLs hardcoded do backend no cliente browser, renova o JWT silenciosamente antes do vencimento (`AuthProvider`) e envia `Idempotency-Key` nos fluxos de agendamento (`BookingWizard` e `BalcaoTab`).

---

## 5. Comandos Úteis de Desenvolvimento, Build e Validação

### Backend (executar em `backend/`)
- **Rodar testes (suíte completa JUnit 5: unitários + integração Testcontainers PostgreSQL 16 via Docker):**
  - Windows PowerShell: `.\mvnw.cmd test`
  - Linux/macOS/CI: `./mvnw test -B`
- **Rodar apenas testes unitários (sem Docker):**
  - Windows PowerShell: `.\mvnw.cmd test "-Dtest=!*IntegrationTest,!ProjetoBarberApplicationTests,!P0LgpdSecurityRegressionTest"`
- **Rodar API em modo desenvolvimento (`dev` — requer PostgreSQL local em `localhost:5432/barber_db`):**
  - Subir banco local isolado via Docker na raiz (sem exigir `.env` de produção): `docker compose -f docker-compose.local-db.yml up -d`
  - Iniciar backend: `.\mvnw.cmd spring-boot:run` (ou `./mvnw spring-boot:run`)

### Web (executar em `web/`)
- **Instalar dependências:** `npm ci` (ou `npm install`)
- **Desenvolvimento:** `npm run dev` (porta `3000`, proxy para `BACKEND_URL` ou `http://127.0.0.1:8080`)
- **Validação estática:** `npm run typecheck` (`tsc --noEmit`) e `npm run lint` (`next lint`)
- **Testes unitários:** `npm test` (Vitest + Testing Library, ambiente `jsdom`)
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
  2. Se alterou `shared/`, `web/` ou `mobile/` -> rodar typecheck (`npx tsc --noEmit`), lint e, no `web/`, `npm test` nos pacotes afetados.
  3. Se alterou versões, estrutura, variáveis de ambiente ou contratos críticos -> atualizar este `AGENTS.md` e o `.env.example` / `README.md` correspondentes.
