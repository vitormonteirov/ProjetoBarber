import { describe, expect, it } from 'vitest';
import { resolverDestinoInterno } from './safe-redirect';

const ORIGIN = 'https://tenoriosbarber.com.br';

describe('resolverDestinoInterno (anti open redirect)', () => {
  it.each([
    ['/gestor', '/gestor'],
    ['/meus-agendamentos?aba=futuros', '/meus-agendamentos?aba=futuros'],
    ['/barbeiro#hoje', '/barbeiro#hoje'],
  ])('aceita caminho interno %s', (entrada, esperado) => {
    expect(resolverDestinoInterno(entrada, ORIGIN)).toBe(esperado);
  });

  it.each([
    ['tab após a barra', '/\t/evil.example'],
    ['quebra de linha após a barra', '/\n/evil.example'],
    ['retorno de carro', '/\r/evil.example'],
    ['protocol-relative', '//evil.example'],
    ['barra invertida', '/\\evil.example'],
    ['URL absoluta', 'https://evil.example/login'],
    ['javascript:', 'javascript:alert(1)'],
    ['dot-segment que vira //', '/.//evil.example'],
    ['relativo sem barra', 'evil.example'],
    ['loop para o login', '/login?next=/gestor'],
    ['vazio', ''],
  ])('rejeita %s', (_nome, entrada) => {
    expect(resolverDestinoInterno(entrada, ORIGIN)).toBeNull();
  });

  it('rejeita o payload real vindo da query string (?next=/%09/evil.example)', () => {
    const next = new URLSearchParams('next=/%09/evil.example').get('next');
    expect(resolverDestinoInterno(next, ORIGIN)).toBeNull();
  });
});
