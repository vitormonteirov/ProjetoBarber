/** Margem máxima: renova até 60 min antes do vencimento (token padrão de 8h). */
export const MAX_REFRESH_MARGIN_MS = 60 * 60 * 1000;
/** Intervalo mínimo entre agendamentos de refresh, para nunca martelar o backend. */
export const MIN_REFRESH_DELAY_MS = 5_000;

export interface JwtTimes {
  /** Vencimento em ms (claim `exp`). */
  expMs: number;
  /** Emissão em ms (claim `iat`), quando presente. */
  iatMs: number | null;
}

export function decodeJwtTimes(token: string): JwtTimes | null {
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return null;
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(Math.ceil(base64.length / 4) * 4, '=');
    const decoded = JSON.parse(globalThis.atob(padded)) as { exp?: unknown; iat?: unknown };
    if (typeof decoded.exp !== 'number') return null;
    return {
      expMs: decoded.exp * 1000,
      iatMs: typeof decoded.iat === 'number' ? decoded.iat * 1000 : null,
    };
  } catch {
    return null;
  }
}

/**
 * Quanto esperar antes de renovar o token. A margem é a menor entre 60 min e METADE da vida útil do
 * token: com uma margem fixa de 60 min, um JWT_EXPIRATION_HOURS=1 fazia `restante - margem` ser <= 0
 * logo após cada refresh, e todas as abas renovavam a cada 5s indefinidamente.
 */
export function calcularAtrasoRefreshMs(times: JwtTimes, nowMs: number): number {
  const restanteMs = times.expMs - nowMs;
  const vidaUtilMs = times.iatMs !== null && times.iatMs < times.expMs ? times.expMs - times.iatMs : restanteMs;
  const margemMs = Math.min(MAX_REFRESH_MARGIN_MS, Math.max(0, vidaUtilMs) / 2);
  return Math.max(MIN_REFRESH_DELAY_MS, restanteMs - margemMs);
}
