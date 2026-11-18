import { NextRequest, NextResponse } from 'next/server';

export const dynamic = 'force-dynamic';

const INTERNAL_PROXY_SECRET_HEADER = 'x-internal-proxy-secret';

function getBackendBaseUrl(): string {
  return (process.env.BACKEND_URL ?? 'http://127.0.0.1:8080').replace(/\/+$/, '');
}

async function proxyRequest(
  req: NextRequest,
  context: { params: Promise<{ path: string[] }> },
): Promise<NextResponse> {
  const { path } = await context.params;
  const targetUrl = `${getBackendBaseUrl()}/api/${path.join('/')}${req.nextUrl.search}`;

  const headers = new Headers();
  const forwardHeaders = [
    'accept',
    'authorization',
    'content-type',
    'x-correlation-id',
    'x-forwarded-proto',
    'x-forwarded-host',
  ];
  for (const key of forwardHeaders) {
    const val = req.headers.get(key);
    if (val) headers.set(key, val);
  }

  const realIp =
    req.headers.get('cf-connecting-ip')?.trim() ||
    req.headers.get('x-real-ip')?.trim() ||
    null;
  const forwardedFor = req.headers.get('x-forwarded-for')?.trim() || realIp;

  if (forwardedFor) {
    headers.set('x-forwarded-for', forwardedFor);
  }
  if (realIp) {
    headers.set('x-real-ip', realIp);
  }

  const proxySecret = process.env.INTERNAL_PROXY_SECRET?.trim();
  if (proxySecret) {
    headers.set(INTERNAL_PROXY_SECRET_HEADER, proxySecret);
  }

  const hasBody = req.method !== 'GET' && req.method !== 'HEAD';
  const body = hasBody ? await req.arrayBuffer() : undefined;

  try {
    const upstream = await fetch(targetUrl, {
      method: req.method,
      headers,
      body: body && body.byteLength > 0 ? body : undefined,
      cache: 'no-store',
    });

    if (upstream.status === 204) {
      return new NextResponse(null, { status: 204 });
    }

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

    const payload = await upstream.arrayBuffer();
    return new NextResponse(payload, {
      status: upstream.status,
      headers: resHeaders,
    });
  } catch {
    return NextResponse.json(
      {
        title: 'Serviço Indisponível',
        detail: 'Não foi possível alcançar a API do backend.',
        status: 502,
      },
      { status: 502 },
    );
  }
}

export const GET = proxyRequest;
export const POST = proxyRequest;
export const PUT = proxyRequest;
export const PATCH = proxyRequest;
export const DELETE = proxyRequest;
export const OPTIONS = proxyRequest;
