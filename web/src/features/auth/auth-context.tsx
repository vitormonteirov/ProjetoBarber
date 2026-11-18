'use client';

import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { LoginDTO, LoginResponseDTO, RegistroDTO, Role, SessionUser } from '@shared/types/api';
import {
  clearStoredSession,
  getStoredToken,
  getStoredUserRaw,
  saveStoredSession,
} from '@/lib/api/client';
import { authApi } from '@/lib/api/endpoints';

interface AuthContextValue {
  user: SessionUser | null;
  isHydrated: boolean;
  login: (dto: LoginDTO) => Promise<SessionUser>;
  registrar: (dto: RegistroDTO) => Promise<SessionUser>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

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
  const [user, setUser] = useState<SessionUser | null>(null);
  const [isHydrated, setIsHydrated] = useState(false);

  useEffect(() => {
    try {
      const token = getStoredToken();
      const raw = getStoredUserRaw();
      if (token && raw) {
        setUser(JSON.parse(raw) as SessionUser);
      }
    } catch {
      clearStoredSession();
    } finally {
      setIsHydrated(true);
    }
  }, []);

  const persistAuth = useCallback((data: LoginResponseDTO): SessionUser => {
    const sessionUser = toSessionUser(data);
    saveStoredSession(data.token, JSON.stringify(sessionUser));
    setUser(sessionUser);
    return sessionUser;
  }, []);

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
    clearStoredSession();
    setUser(null);
  }, []);

  const value = useMemo(
    () => ({ user, isHydrated, login, registrar, logout }),
    [user, isHydrated, login, registrar, logout],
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
