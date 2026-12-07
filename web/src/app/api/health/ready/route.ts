import { NextResponse } from 'next/server';

export const dynamic = 'force-dynamic';

/**
 * Healthcheck profundo (readiness) para monitoramento externo (UptimeRobot/BetterStack/Uptime Kuma).
 *
 * Consulta o /actuator/health do backend pela rede interna: o Spring agrega o indicador do
 * DataSource, então a resposta fica DOWN/503 se o backend OU o PostgreSQL caírem.
 *
 * O /api/health continua leve (liveness) para o HEALTHCHECK do Docker e o indicador de conexão
 * da Navbar: usá-lo aqui faria uma queda do banco marcar o container web como unhealthy e
 * o polling de todas as abas abertas geraria consultas ao PostgreSQL.
 *
 * O resultado fica em cache por alguns segundos para que chamadas repetidas (ou abusivas) a
 * este endpoint público não se convertam em carga no banco.
 */

const UPSTREAM_TIMEOUT_MS = 3_000;
const CACHE_TTL_MS = 10_000;

type Resultado = { ok: boolean; backend: 'up' | 'down' | 'unreachable' };

let cache: { resultado: Resultado; expiraEm: number } | null = null;
let emAndamento: Promise<Resultado> | null = null;

function getBackendOrigin(): string {
  return (process.env.BACKEND_URL ?? 'http://127.0.0.1:8080').replace(/\/+$/, '');
}

async function consultarBackend(): Promise<Resultado> {
  try {
    const response = await fetch(`${getBackendOrigin()}/actuator/health`, {
      cache: 'no-store',
      redirect: 'manual',
      signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS),
      headers: { accept: 'application/json' },
    });
    if (!response.ok) {
      return { ok: false, backend: 'down' };
    }
    const body = (await response.json().catch(() => null)) as { status?: unknown } | null;
    return body?.status === 'UP' ? { ok: true, backend: 'up' } : { ok: false, backend: 'down' };
  } catch {
    return { ok: false, backend: 'unreachable' };
  }
}

async function obterResultado(): Promise<Resultado> {
  const agora = Date.now();
  if (cache && cache.expiraEm > agora) {
    return cache.resultado;
  }
  // Coalesce chamadas simultâneas numa única consulta ao backend
  emAndamento ??= consultarBackend()
    .then((resultado) => {
      cache = { resultado, expiraEm: Date.now() + CACHE_TTL_MS };
      return resultado;
    })
    .finally(() => {
      emAndamento = null;
    });
  return emAndamento;
}

export async function GET(): Promise<NextResponse> {
  const resultado = await obterResultado();
  return NextResponse.json(
    { status: resultado.ok ? 'ok' : 'degraded', backend: resultado.backend },
    {
      status: resultado.ok ? 200 : 503,
      headers: { 'cache-control': 'no-store, no-cache, must-revalidate' },
    },
  );
}
