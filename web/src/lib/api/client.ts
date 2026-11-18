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

type RequestOptions = Omit<RequestInit, 'body'> & {
  body?: unknown;
  timeoutMs?: number;
};

export async function apiRequest<T>(
  endpoint: string,
  options: RequestOptions = {},
): Promise<T> {
  const { body, headers: customHeaders, timeoutMs = 12000, ...rest } = options;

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

  try {
    const response = await fetch(`${API_BASE_URL}${endpoint}`, {
      ...rest,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: options.signal ?? controller.signal,
    });

    if (!response.ok) {
      if (response.status === 401 && !endpoint.startsWith('/auth/')) {
        clearStoredSession();
      }
      let problem: ApiProblemDetail | undefined;
      try {
        problem = (await response.json()) as ApiProblemDetail;
      } catch {
        problem = undefined;
      }
      const message = extractApiErrorMessage(problem, response.status);
      throw new ApiError(message, response.status, problem);
    }

    if (response.status === 204) {
      return undefined as T;
    }

    return (await response.json()) as T;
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
