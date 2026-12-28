import type { ApiProblemDetail } from '../types/api';

/** A partir deste número de erros seguidos no mesmo e-mail, a tela destaca a recuperação de senha. */
export const FALHAS_PARA_SUGERIR_RECUPERACAO = 3;

const TIPO_LOGIN_EM_ESPERA = 'https://barber.dev/errors/login-throttled';

/**
 * Segundos de espera quando o login daquele e-mail está em espera progressiva; null em outros erros
 * (inclusive no 429 do limite por IP, que não depende do e-mail digitado).
 */
export function obterEsperaLoginSegundos(payload: unknown): number | null {
  if (!payload || typeof payload !== 'object') return null;
  const { type, retryAfterSeconds } = payload as ApiProblemDetail;
  if (type !== TIPO_LOGIN_EM_ESPERA) return null;
  return typeof retryAfterSeconds === 'number' && retryAfterSeconds > 0 ? retryAfterSeconds : null;
}

/** 75 -> "1:15" */
export function formatarContagem(segundos: number): string {
  const total = Math.max(0, Math.ceil(segundos));
  return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, '0')}`;
}
