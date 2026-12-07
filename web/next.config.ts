import type { NextConfig } from 'next';

// A CSP das páginas HTML (com nonce por requisição, sem 'unsafe-inline' em script-src) é aplicada em
// src/middleware.ts. Aqui fica apenas a política restritiva para respostas que não são HTML
// (proxy /api, healthcheck), que nunca devem executar script nem ser embutidas.
const apiContentSecurityPolicy = "default-src 'none'; frame-ancestors 'none'";

const nextConfig: NextConfig = {
  output: 'standalone',
  poweredByHeader: false,
  productionBrowserSourceMaps: false,
  experimental: {
    externalDir: true,
  },
  async headers() {
    return [
      {
        source: '/(.*)',
        headers: [
          { key: 'X-Frame-Options', value: 'DENY' },
          { key: 'X-Content-Type-Options', value: 'nosniff' },
          { key: 'Referrer-Policy', value: 'strict-origin-when-cross-origin' },
          { key: 'X-DNS-Prefetch-Control', value: 'off' },
          {
            key: 'Permissions-Policy',
            value: 'camera=(), microphone=(), geolocation=(), payment=(), usb=()',
          },
        ],
      },
      {
        source: '/api/(.*)',
        headers: [{ key: 'Content-Security-Policy', value: apiContentSecurityPolicy }],
      },
      {
        source: '/(gestor|barbeiro|meus-agendamentos|redefinir-senha)(.*)',
        headers: [
          { key: 'Cache-Control', value: 'no-store, no-cache, must-revalidate, private' },
        ],
      },
    ];
  },
};

export default nextConfig;
