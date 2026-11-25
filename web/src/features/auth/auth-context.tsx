'use client';

import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import type { LoginDTO, LoginResponseDTO, RegistroDTO, Role, SessionUser } from '@shared/types/api';
import {
  clearStoredSession,
  getStoredToken,
  getStoredUserRaw,
  registerUnauthorizedHandler,
  saveStoredSession,
} from '@/lib/api/client';
import { authApi } from '@/lib/api/endpoints';

interface AuthContextValue {
  user: SessionUser | null;
  isHydrated: boolean;
  login: (dto: LoginDTO) => Promise<SessionUser>;
  registrar: (dto: RegistroDTO) => Promise<SessionUser>;
  logout: () => void;
  /** Autoexclusão (LGPD): anonimiza a conta no servidor e encerra a sessão local. */
  excluirConta: (senha: string) => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

const VALID_ROLES: ReadonlySet<string> = new Set<Role>([
  'ROLE_CLIENTE',
  'ROLE_BARBEIRO',
  'ROLE_GESTOR',
]);

function isValidSessionUser(value: unknown): value is SessionUser {
  if (!value || typeof value !== 'object') return false;
  const candidate = value as Record<string, unknown>;
  return (
    typeof candidate.id === 'number' &&
    Number.isFinite(candidate.id) &&
    typeof candidate.nome === 'string' &&
    typeof candidate.email === 'string' &&
    typeof candidate.role === 'string' &&
    VALID_ROLES.has(candidate.role)
  );
}

function isJwtExpired(token: string): boolean {
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return true;
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(Math.ceil(base64.length / 4) * 4, '=');
    const decoded = JSON.parse(window.atob(padded)) as { exp?: number };
    if (typeof decoded.exp !== 'number') return true;
    return decoded.exp * 1000 <= Date.now();
  } catch {
    return true;
  }
}

export function getDefaultRouteForRole(role: Role): string {
  switch (role) {
    case 'ROLE_GESTOR':
      return '/gestor';
    case 'ROLE_BARBEIRO':
      return '/barbeiro';
    case 'ROLE_CLIENTE':
    default:
      return '/agendar';
  }
}

export function getRoleLabel(role: Role): string {
  switch (role) {
    case 'ROLE_GESTOR':
      return 'Gestor';
    case 'ROLE_BARBEIRO':
      return 'Barbeiro';
    case 'ROLE_CLIENTE':
    default:
      return 'Cliente';
  }
}

function toSessionUser(data: LoginResponseDTO): SessionUser {
  return {
    id: data.id,
    nome: data.nome,
    email: data.email,
    role: data.role,
  };
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<SessionUser | null>(null);
  const [isHydrated, setIsHydrated] = useState(false);

  useEffect(() => {
    try {
      const token = getStoredToken();
      const raw = getStoredUserRaw();
      if (token && raw && !isJwtExpired(token)) {
        const parsed: unknown = JSON.parse(raw);
        if (isValidSessionUser(parsed)) {
          setUser(parsed);
        } else {
          clearStoredSession();
        }
      } else if (token || raw) {
        clearStoredSession();
      }
    } catch {
      clearStoredSession();
    } finally {
      setIsHydrated(true);
    }
  }, []);

  useEffect(() => {
    registerUnauthorizedHandler(() => {
      setUser(null);
      queryClient.clear();
    });
    return () => registerUnauthorizedHandler(null);
  }, [queryClient]);

  const persistAuth = useCallback(
    (data: LoginResponseDTO): SessionUser => {
      const sessionUser = toSessionUser(data);
      queryClient.clear();
      saveStoredSession(data.token, JSON.stringify(sessionUser));
      setUser(sessionUser);
      return sessionUser;
    },
    [queryClient],
  );

  const login = useCallback(
    async (dto: LoginDTO) => {
      const data = await authApi.login(dto);
      return persistAuth(data);
    },
    [persistAuth],
  );

  const registrar = useCallback(
    async (dto: RegistroDTO) => {
      const data = await authApi.registrar(dto);
      return persistAuth(data);
    },
    [persistAuth],
  );

  const logout = useCallback(() => {
    const token = getStoredToken();
    if (token) {
      void authApi.logout().catch(() => undefined);
    }
    clearStoredSession();
    queryClient.clear();
    setUser(null);
  }, [queryClient]);

  const excluirConta = useCallback(
    async (senha: string) => {
      await authApi.excluirConta(senha);
      // O servidor já revogou todos os tokens: limpa apenas o estado local (sem chamar /logout)
      clearStoredSession();
      queryClient.clear();
      setUser(null);
    },
    [queryClient],
  );

  const value = useMemo(
    () => ({ user, isHydrated, login, registrar, logout, excluirConta }),
    [user, isHydrated, login, registrar, logout, excluirConta],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth deve ser usado dentro de AuthProvider.');
  }
  return ctx;
}
