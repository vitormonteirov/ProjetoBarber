import { extractApiErrorMessage } from '@shared/utils/formatters';
import { getApiBaseUrl } from './config';

let authTokenMemory: string | null = null;
let onUnauthorizedHandler: (() => void) | null = null;

export function setAuthTokenMemory(token: string | null) {
  authTokenMemory = token;
}

export function getAuthTokenMemory(): string | null {
  return authTokenMemory;
}

export function registerUnauthorizedHandler(handler: () => void) {
  onUnauthorizedHandler = handler;
}

export class ApiError extends Error {
  status: number;
  payload?: unknown;

  constructor(message: string, status: number, payload?: unknown) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.payload = payload;
  }
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  headers?: Record<string, string>;
  timeoutMs?: number;
}

export async function apiRequest<T>(
  endpoint: string,
  options: RequestOptions = {},
): Promise<T> {
  const { method = 'GET', body, headers = {}, timeoutMs = 10000 } = options;

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  const reqHeaders: Record<string, string> = {
    Accept: 'application/json',
    ...headers,
  };

  if (body !== undefined) {
    reqHeaders['Content-Type'] = 'application/json';
  }

  if (authTokenMemory) {
    reqHeaders.Authorization = `Bearer ${authTokenMemory}`;
  }

  const baseUrl = getApiBaseUrl();

  try {
    const response = await fetch(`${baseUrl}${endpoint}`, {
      method,
      headers: reqHeaders,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });

    if (response.status === 204) {
      return undefined as T;
    }

    const rawText = await response.text();
    let payload: unknown = null;
    if (rawText) {
      try {
        payload = JSON.parse(rawText);
      } catch {
        payload = { message: rawText };
      }
    }

    if (!response.ok) {
      if (response.status === 401 && endpoint !== '/auth/login') {
        onUnauthorizedHandler?.();
      }
      const message = extractApiErrorMessage(payload, response.status);
      throw new ApiError(message, response.status, payload);
    }

    return payload as T;
  } catch (err) {
    if (err instanceof ApiError) throw err;
    if (err instanceof Error && err.name === 'AbortError') {
      throw new ApiError(
        'A conexão demorou mais que o esperado. Verifique sua internet e tente novamente.',
        0,
      );
    }
    throw new ApiError(
      'Não foi possível conectar ao servidor da barbearia. Confira se o backend está online.',
      0,
    );
  } finally {
    clearTimeout(timer);
  }
}
