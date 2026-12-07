import { extractApiErrorMessage } from '@shared/utils/formatters';
import type { ApiProblemDetail } from '@shared/types/api';

const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL ?? '/api';
const TOKEN_KEY = 'barber_session_token';
const USER_KEY = 'barber_session_user';

export class ApiError extends Error {
  readonly status: number;
  readonly problem?: ApiProblemDetail;

  constructor(message: string, status: number, problem?: ApiProblemDetail) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
  }
}

export function getStoredToken(): string | null {
  if (typeof window === 'undefined') return null;
  return window.sessionStorage.getItem(TOKEN_KEY);
}

export function clearStoredSession(): void {
  if (typeof window === 'undefined') return;
  window.sessionStorage.removeItem(TOKEN_KEY);
  window.sessionStorage.removeItem(USER_KEY);
}

export function saveStoredSession(token: string, userJson: string): void {
  if (typeof window === 'undefined') return;
  window.sessionStorage.setItem(TOKEN_KEY, token);
  window.sessionStorage.setItem(USER_KEY, userJson);
}

export function getStoredUserRaw(): string | null {
  if (typeof window === 'undefined') return null;
  return window.sessionStorage.getItem(USER_KEY);
}

let onUnauthorizedCallback: (() => void) | null = null;

export function registerUnauthorizedHandler(handler: (() => void) | null): void {
  onUnauthorizedCallback = handler;
}

type RequestOptions = Omit<RequestInit, 'body'> & {
  body?: unknown;
  timeoutMs?: number;
};

export async function apiRequest<T>(
  endpoint: string,
  options: RequestOptions = {},
): Promise<T> {
  const { body, headers: customHeaders, timeoutMs = 12000, signal: externalSignal, ...rest } = options;

  const headers = new Headers(customHeaders);
  if (body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  const token = getStoredToken();
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  const combinedSignal =
    externalSignal && typeof AbortSignal !== 'undefined' && 'any' in AbortSignal
      ? AbortSignal.any([externalSignal, controller.signal])
      : externalSignal ?? controller.signal;

  try {
    const response = await fetch(`${API_BASE_URL}${endpoint}`, {
      ...rest,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: combinedSignal,
    });

    if (!response.ok) {
      if (response.status === 401 && !endpoint.startsWith('/auth/')) {
        clearStoredSession();
        onUnauthorizedCallback?.();
      }
      let problem: ApiProblemDetail | undefined;
      try {
        const contentType = response.headers.get('content-type') ?? '';
        if (contentType.includes('json')) {
          problem = (await response.json()) as ApiProblemDetail;
        }
      } catch {
        problem = undefined;
      }
      const message = extractApiErrorMessage(problem, response.status);
      throw new ApiError(message, response.status, problem);
    }

    // 202 Accepted (ex.: /auth/esqueci-senha), 204 e 205 podem vir sem corpo:
    // ler como texto evita SyntaxError do response.json() em respostas vazias.
    if (response.status === 204 || response.status === 205) {
      return undefined as T;
    }

    const raw = await response.text();
    if (!raw.trim()) {
      return undefined as T;
    }
    return JSON.parse(raw) as T;
  } catch (err) {
    if (err instanceof ApiError) throw err;
    if (err instanceof DOMException && err.name === 'AbortError') {
      throw new ApiError(
        'A conexão demorou mais que o esperado. Verifique sua internet e tente novamente.',
        408,
      );
    }
    throw new ApiError(
      'Não foi possível conectar ao servidor da barbearia. Verifique se a API está ativa.',
      0,
    );
  } finally {
    clearTimeout(timer);
  }
}
