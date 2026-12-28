import { describe, expect, it, vi } from 'vitest';
import { catalogoApi } from './endpoints';

describe('verificarConexao', () => {
  it('consulta o readiness e fica online só com backend e banco no ar', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('{}', { status: 200 }));
    await expect(catalogoApi.verificarConexao()).resolves.toBe(true);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/health/ready');
  });

  it('fica indisponível quando o backend ou o banco caem (503) ou a rede falha', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(new Response('{}', { status: 503 }));
    await expect(catalogoApi.verificarConexao()).resolves.toBe(false);

    vi.spyOn(globalThis, 'fetch').mockRejectedValueOnce(new TypeError('Failed to fetch'));
    await expect(catalogoApi.verificarConexao()).resolves.toBe(false);
  });
});
