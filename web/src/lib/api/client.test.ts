import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, apiRequest } from './client';

function mockFetch(response: Response) {
  return vi.spyOn(globalThis, 'fetch').mockResolvedValue(response);
}

describe('apiRequest', () => {
  afterEach(() => {
    window.sessionStorage.clear();
  });

  it('aceita 202 Accepted sem corpo (fluxo /auth/esqueci-senha) sem lançar erro de conexão', async () => {
    mockFetch(new Response(null, { status: 202 }));
    await expect(apiRequest<void>('/auth/esqueci-senha', { method: 'POST', body: { email: 'a@b.com' } }))
      .resolves.toBeUndefined();
  });

  it('aceita 204 No Content', async () => {
    mockFetch(new Response(null, { status: 204 }));
    await expect(apiRequest<void>('/auth/logout', { method: 'POST' })).resolves.toBeUndefined();
  });

  it('aceita 200 com corpo vazio ou só espaços', async () => {
    mockFetch(new Response('   ', { status: 200 }));
    await expect(apiRequest<void>('/qualquer')).resolves.toBeUndefined();
  });

  it('faz o parse de JSON em respostas 2xx com corpo', async () => {
    mockFetch(new Response(JSON.stringify({ id: 7 }), { status: 200, headers: { 'content-type': 'application/json' } }));
    await expect(apiRequest<{ id: number }>('/servicos/7')).resolves.toEqual({ id: 7 });
  });

  it('converte ProblemDetail RFC 7807 em ApiError com o status HTTP', async () => {
    mockFetch(
      new Response(JSON.stringify({ status: 409, detail: 'Horário indisponível.', message: 'Horário indisponível.' }), {
        status: 409,
        headers: { 'content-type': 'application/problem+json' },
      }),
    );
    const erro = await apiRequest('/agendamentos', { method: 'POST', body: {} }).catch((e) => e);
    expect(erro).toBeInstanceOf(ApiError);
    expect((erro as ApiError).status).toBe(409);
  });

  it('envia o token da sessão no header Authorization', async () => {
    window.sessionStorage.setItem('barber_session_token', 'tok-123');
    const spy = mockFetch(new Response(null, { status: 204 }));
    await apiRequest('/auth/logout', { method: 'POST' });
    const headers = spy.mock.calls[0][1]?.headers as Headers;
    expect(headers.get('Authorization')).toBe('Bearer tok-123');
  });
});
