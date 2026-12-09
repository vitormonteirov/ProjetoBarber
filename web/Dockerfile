# ==============================================================================
# ESTÁGIO 1: Dependências e Build do Next.js (com acesso a ../shared)
# Contexto esperado: raiz do repositório (.)
# ==============================================================================
FROM node:22.23.5-alpine AS builder
WORKDIR /app

# Manifesto e lockfile do web primeiro para preservar o cache de `npm ci`
# mesmo quando houver edições em shared/ ou web/src/
COPY web/package.json web/package-lock.json ./web/
WORKDIR /app/web
RUN npm ci

# Camada compartilhada (Opção A) e código-fonte do Next.js
COPY shared/ /app/shared/
COPY web/next.config.ts web/tsconfig.json web/postcss.config.mjs web/eslint.config.mjs ./
COPY web/public/ ./public/
COPY web/src/ ./src/

ENV NEXT_TELEMETRY_DISABLED=1
RUN npm run build

# ==============================================================================
# ESTÁGIO 2: Runtime Standalone Enxuto com Usuário Não-Root e Diretório Imutável
# ==============================================================================
FROM node:22.23.5-alpine AS runner
WORKDIR /app

ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    HOSTNAME=0.0.0.0 \
    PORT=3000 \
    TZ=America/Sao_Paulo

# apk upgrade aplica as correções de CVE dos pacotes da base Alpine publicadas antes de sair
# uma nova tag da imagem node (mesma ideia do --upgrade no backend/Dockerfile).
RUN apk upgrade --no-cache \
    && apk add --no-cache tzdata \
    && cp /usr/share/zoneinfo/America/Sao_Paulo /etc/localtime \
    && echo "America/Sao_Paulo" > /etc/timezone \
    && addgroup -S nodejs && adduser -S nextjs -G nodejs \
    # O runtime só executa `node server.js`: remove npm/npx, corepack e yarn que vêm na imagem base
    # (fonte recorrente de CVEs no Trivy e superfície desnecessária em produção)
    && rm -rf /usr/local/lib/node_modules/npm /usr/local/lib/node_modules/corepack /opt/yarn-* \
       /usr/local/bin/npm /usr/local/bin/npx /usr/local/bin/corepack /usr/local/bin/yarn /usr/local/bin/yarnpkg

COPY --from=builder --chown=root:nodejs /app/web/.next/standalone ./
COPY --from=builder --chown=root:nodejs /app/web/.next/static ./.next/static
COPY --from=builder --chown=root:nodejs /app/web/public ./public

USER nextjs

EXPOSE 3000

HEALTHCHECK --interval=15s --timeout=5s --start-period=20s --retries=3 \
    CMD node -e "fetch('http://127.0.0.1:3000/api/health').then(r => process.exit(r.ok ? 0 : 1)).catch(() => process.exit(1))"

CMD ["node", "server.js"]
