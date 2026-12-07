import { describe, expect, it } from 'vitest';
import {
  MAX_REFRESH_MARGIN_MS,
  MIN_REFRESH_DELAY_MS,
  calcularAtrasoRefreshMs,
  decodeJwtTimes,
} from './refresh-schedule';

const HORA = 60 * 60 * 1000;

function fakeJwt(payload: Record<string, unknown>): string {
  const b64 = (o: unknown) => btoa(JSON.stringify(o)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_');
  return `${b64({ alg: 'HS256' })}.${b64(payload)}.assinatura`;
}

describe('calcularAtrasoRefreshMs', () => {
  it('token padrão de 8h: renova 60 min antes do vencimento', () => {
    const now = 1_000_000_000;
    const atraso = calcularAtrasoRefreshMs({ iatMs: now, expMs: now + 8 * HORA }, now);
    expect(atraso).toBe(8 * HORA - MAX_REFRESH_MARGIN_MS);
  });

  it('token de 1h logo após o refresh: espera ~30 min (não entra em loop de 5s)', () => {
    const now = 1_000_000_000;
    const atraso = calcularAtrasoRefreshMs({ iatMs: now, expMs: now + HORA }, now);
    expect(atraso).toBe(HORA / 2);
    expect(atraso).toBeGreaterThan(MIN_REFRESH_DELAY_MS);
  });

  it('sem iat: usa o tempo restante como vida útil', () => {
    const now = 1_000_000_000;
    expect(calcularAtrasoRefreshMs({ iatMs: null, expMs: now + HORA }, now)).toBe(HORA / 2);
  });

  it('perto do vencimento respeita o atraso mínimo', () => {
    const now = 1_000_000_000;
    const atraso = calcularAtrasoRefreshMs({ iatMs: now - 8 * HORA + 1_000, expMs: now + 1_000 }, now);
    expect(atraso).toBe(MIN_REFRESH_DELAY_MS);
  });
});

describe('decodeJwtTimes', () => {
  it('lê exp e iat em milissegundos', () => {
    expect(decodeJwtTimes(fakeJwt({ exp: 2_000, iat: 1_000 }))).toEqual({ expMs: 2_000_000, iatMs: 1_000_000 });
  });

  it('retorna null para token malformado ou sem exp', () => {
    expect(decodeJwtTimes('abc')).toBeNull();
    expect(decodeJwtTimes(fakeJwt({ iat: 1 }))).toBeNull();
  });
});
