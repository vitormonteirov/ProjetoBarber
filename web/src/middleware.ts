import { NextResponse, type NextRequest } from 'next/server';

/**
 * Content-Security-Policy com nonce por requisição.
 *
 * O token de sessão fica no sessionStorage; por isso o script-src NÃO pode ter 'unsafe-inline' (com ele,
 * qualquer XSS injetado executaria e leria o token). Cada resposta HTML recebe um nonce aleatório; o
 * Next.js o aplica automaticamente aos próprios scripts ao ler o header CSP da requisição, e
 * 'strict-dynamic' autoriza apenas os chunks carregados por esses scripts confiáveis.
 *
 * Requer renderização dinâmica (ver `export const dynamic` em app/layout.tsx): páginas pré-renderizadas
 * no build não teriam o nonce.
 */
export function middleware(request: NextRequest) {
  const nonce = btoa(crypto.randomUUID());
  const isDev = process.env.NODE_ENV !== 'production';

  const csp = [
    "default-src 'self'",
    "base-uri 'self'",
    "form-action 'self'",
    "frame-ancestors 'none'",
    "object-src 'none'",
    "img-src 'self' data: blob: https:",
    "font-src 'self' data: https://fonts.gstatic.com",
    // Estilos inline continuam necessários (Next/Tailwind); o risco crítico de XSS está em script-src.
    "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com",
    // 'unsafe-eval' somente em desenvolvimento (React Refresh / HMR).
    `script-src 'self' 'nonce-${nonce}' 'strict-dynamic'${isDev ? " 'unsafe-eval'" : ''}`,
    `connect-src 'self'${isDev ? ' ws: wss:' : ''}`,
  ].join('; ');

  const requestHeaders = new Headers(request.headers);
  requestHeaders.set('x-nonce', nonce);
  requestHeaders.set('Content-Security-Policy', csp);

  const response = NextResponse.next({ request: { headers: requestHeaders } });
  response.headers.set('Content-Security-Policy', csp);
  return response;
}

export const config = {
  matcher: [
    {
      // Páginas HTML apenas: o proxy /api, assets estáticos e imagens não precisam de nonce.
      source: '/((?!api/|_next/static|_next/image|favicon.ico|.*\\.(?:png|jpg|jpeg|svg|webp|ico|txt|xml)$).*)',
      missing: [
        { type: 'header', key: 'next-router-prefetch' },
        { type: 'header', key: 'purpose', value: 'prefetch' },
      ],
    },
  ],
};
