# ==============================================================================
# ESTÁGIO 1: Dependências e Build do Next.js (com acesso a ../shared)
# Contexto esperado: raiz do repositório (.)
# ==============================================================================
FROM node:22-alpine AS builder
WORKDIR /app

# Camada compartilhada (Opção A)
COPY shared/ ./shared/

# Manifesto e lockfile do web
COPY web/package.json web/package-lock.json ./web/
WORKDIR /app/web
RUN npm ci

# Código-fonte e configs do Next.js
COPY web/next.config.ts web/tsconfig.json web/postcss.config.mjs web/eslint.config.mjs ./
COPY web/public/ ./public/
COPY web/src/ ./src/

ENV NEXT_TELEMETRY_DISABLED=1
RUN npm run build

# ==============================================================================
# ESTÁGIO 2: Runtime Standalone Enxuto com Usuário Não-Root
# ==============================================================================
FROM node:22-alpine AS runner
WORKDIR /app

ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    HOSTNAME=0.0.0.0 \
    PORT=3000 \
    TZ=America/Sao_Paulo

RUN apk add --no-cache tzdata curl \
    && cp /usr/share/zoneinfo/America/Sao_Paulo /etc/localtime \
    && echo "America/Sao_Paulo" > /etc/timezone \
    && addgroup -S nodejs && adduser -S nextjs -G nodejs

COPY --from=builder /app/web/.next/standalone ./
COPY --from=builder /app/web/.next/static ./.next/static
COPY --from=builder /app/web/public ./public

RUN chown -R nextjs:nodejs /app
USER nextjs

EXPOSE 3000

HEALTHCHECK --interval=15s --timeout=5s --start-period=20s --retries=3 \
    CMD curl -fsS http://127.0.0.1:3000/ > /dev/null || exit 1

CMD ["node", "server.js"]
