import { NextRequest, NextResponse } from 'next/server';

export const dynamic = 'force-dynamic';

const INTERNAL_PROXY_SECRET_HEADER = 'x-internal-proxy-secret';
const DEFAULT_MAX_PROXY_BODY_BYTES = 131_072; // 128 KB
const UPSTREAM_TIMEOUT_MS = 15_000;
const INVALID_SEGMENT_PATTERN = /[/\\?%#]|[\u0000-\u001f\u007f]/;
// Literal IPv4/IPv6 único (sem vírgulas/espaços), validado novamente no RateLimitingFilter
const CLIENT_IP_PATTERN = /^[0-9a-fA-F.:]{2,45}$/;

function getBackendOrigin(): URL {
  const raw = (process.env.BACKEND_URL ?? 'http://127.0.0.1:8080').replace(/\/+$/, '');
  return new URL(raw);
}

function getMaxProxyBodyBytes(): number {
  const parsed = Number(process.env.MAX_PROXY_BODY_BYTES ?? DEFAULT_MAX_PROXY_BODY_BYTES);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : DEFAULT_MAX_PROXY_BODY_BYTES;
}

function buildSafeTargetUrl(segments: string[], search: string): URL | null {
  if (!Array.isArray(segments) || segments.length === 0) {
    return null;
  }

  const encodedSegments: string[] = [];
  for (const rawSeg of segments) {
    const seg = rawSeg.trim();
    if (!seg || seg === '.' || seg.includes('..') || INVALID_SEGMENT_PATTERN.test(seg)) {
      return null;
    }
    encodedSegments.push(encodeURIComponent(seg));
  }

  const backendOrigin = getBackendOrigin();
  const target = new URL(`/api/${encodedSegments.join('/')}${search}`, backendOrigin);

  // Garante que nenhuma normalização de URL escape da origem interna ou do prefixo /api/
  if (target.origin !== backendOrigin.origin || !target.pathname.startsWith('/api/')) {
    return null;
  }

  return target;
}

async function readBoundedBody(req: NextRequest, maxBytes: number): Promise<Uint8Array | 'TOO_LARGE' | undefined> {
  const contentLengthHeader = req.headers.get('content-length');
  if (contentLengthHeader) {
    const declared = Number(contentLengthHeader);
    if (Number.isFinite(declared) && declared > maxBytes) {
      return 'TOO_LARGE';
    }
  }

  const reader = req.body?.getReader();
  if (!reader) return undefined;

  const chunks: Uint8Array[] = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value) {
        total += value.byteLength;
        if (total > maxBytes) {
          await reader.cancel();
          return 'TOO_LARGE';
        }
        chunks.push(value);
      }
    }
  } finally {
    reader.releaseLock();
  }

  if (total === 0) return undefined;
  const merged = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    merged.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return merged;
}

function buildResponseHeaders(upstream: Response): Headers {
  const resHeaders = new Headers();
  const responseHeadersToForward = [
    'content-type',
    'retry-after',
    'x-ratelimit-limit',
    'x-ratelimit-remaining',
    'x-correlation-id',
  ];
  for (const key of responseHeadersToForward) {
    const val = upstream.headers.get(key);
    if (val) {
      resHeaders.set(key, val);
    }
  }
  resHeaders.set('cache-control', 'no-store, no-cache, must-revalidate, private');
  resHeaders.set('pragma', 'no-cache');
  resHeaders.set('vary', 'Authorization');
  return resHeaders;
}

async function proxyRequest(
  req: NextRequest,
  context: { params: Promise<{ path: string[] }> },
): Promise<NextResponse> {
  const { path } = await context.params;
  const targetUrl = buildSafeTargetUrl(path, req.nextUrl.search);

  if (!targetUrl) {
    return NextResponse.json(
      {
        title: 'Requisição Inválida',
        detail: 'Caminho da API inválido.',
        status: 400,
      },
      {
        status: 400,
        headers: { 'cache-control': 'no-store, private' },
      },
    );
  }

  const headers = new Headers();
  const forwardHeaders = [
    'accept',
    'authorization',
    'content-type',
    'idempotency-key',
    'x-correlation-id',
    'x-forwarded-proto',
  ];
  for (const key of forwardHeaders) {
    const val = req.headers.get(key);
    if (val) headers.set(key, val);
  }

  // IP do cliente: somente X-Real-IP (sobrescrito pelo Caddy com o IP TCP real) ou CF-Connecting-IP
  // quando explicitamente confiável. A cadeia X-Forwarded-For recebida NUNCA é repassada, pois um
  // cliente poderia pré-injetar hops falsos para fugir do rate limiting por IP no backend.
  const trustCloudflare = process.env.TRUST_CLOUDFLARE_HEADERS === 'true';
  const cfIp = trustCloudflare ? req.headers.get('cf-connecting-ip')?.trim() : null;
  const clientIp = cfIp || req.headers.get('x-real-ip')?.trim() || null;

  if (clientIp && CLIENT_IP_PATTERN.test(clientIp)) {
    headers.set('x-forwarded-for', clientIp);
    headers.set('x-real-ip', clientIp);
  }

  const proxySecret = process.env.INTERNAL_PROXY_SECRET?.trim();
  if (proxySecret) {
    headers.set(INTERNAL_PROXY_SECRET_HEADER, proxySecret);
  }

  const hasBody = req.method !== 'GET' && req.method !== 'HEAD';
  let bodyBytes: Uint8Array | undefined;
  if (hasBody) {
    const bounded = await readBoundedBody(req, getMaxProxyBodyBytes());
    if (bounded === 'TOO_LARGE') {
      return NextResponse.json(
        {
          title: 'Payload Muito Grande',
          detail: 'O corpo da requisição excede o limite permitido.',
          status: 413,
        },
        {
          status: 413,
          headers: { 'cache-control': 'no-store, private' },
        },
      );
    }
    bodyBytes = bounded;
  }

  try {
    const upstream = await fetch(targetUrl, {
      method: req.method,
      headers,
      body: bodyBytes ? Buffer.from(bodyBytes) : undefined,
      cache: 'no-store',
      redirect: 'manual',
      signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS),
    });

    const resHeaders = buildResponseHeaders(upstream);

    if (upstream.status === 204) {
      return new NextResponse(null, { status: 204, headers: resHeaders });
    }

    const payload = await upstream.arrayBuffer();
    return new NextResponse(payload, {
      status: upstream.status,
      headers: resHeaders,
    });
  } catch (err) {
    const isTimeout = err instanceof Error && (err.name === 'TimeoutError' || err.name === 'AbortError');
    const status = isTimeout ? 504 : 502;
    return NextResponse.json(
      {
        title: isTimeout ? 'Tempo Limite Excedido' : 'Serviço Indisponível',
        detail: isTimeout
          ? 'A API demorou mais que o esperado para responder.'
          : 'Não foi possível alcançar a API do backend.',
        status,
      },
      {
        status,
        headers: { 'cache-control': 'no-store, private' },
      },
    );
  }
}

export const GET = proxyRequest;
export const POST = proxyRequest;
export const PUT = proxyRequest;
export const PATCH = proxyRequest;
export const DELETE = proxyRequest;
export const OPTIONS = proxyRequest;
