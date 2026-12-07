// @vitest-environment node
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

async function carregarRota() {
  vi.resetModules();
  return import('./route');
}

describe('GET /api/health/ready', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('responde 200 quando o backend (e o PostgreSQL) estão UP', async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ status: 'UP' }), { status: 200 }));
    const { GET } = await carregarRota();

    const res = await GET();

    expect(res.status).toBe(200);
    expect(await res.json()).toEqual({ status: 'ok', backend: 'up' });
    expect(res.headers.get('cache-control')).toContain('no-store');
    expect(String(fetchMock.mock.calls[0][0])).toMatch(/\/actuator\/health$/);
  });

  it('responde 503 quando o actuator reporta DOWN (ex.: banco fora do ar)', async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ status: 'DOWN' }), { status: 503 }));
    const { GET } = await carregarRota();

    const res = await GET();

    expect(res.status).toBe(503);
    expect(await res.json()).toEqual({ status: 'degraded', backend: 'down' });
  });

  it('responde 503 quando o backend está inacessível', async () => {
    fetchMock.mockRejectedValue(new TypeError('fetch failed'));
    const { GET } = await carregarRota();

    const res = await GET();

    expect(res.status).toBe(503);
    expect(await res.json()).toEqual({ status: 'degraded', backend: 'unreachable' });
  });

  it('reaproveita o resultado em cache para não gerar carga no banco a cada chamada', async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ status: 'UP' }), { status: 200 }));
    const { GET } = await carregarRota();

    await Promise.all([GET(), GET()]);
    await GET();

    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});
