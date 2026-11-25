import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import * as SecureStore from 'expo-secure-store';
import { Platform } from 'react-native';
import type { LoginDTO, LoginResponseDTO, RegistroDTO, Role, SessionUser } from '@shared/types/api';
import {
  getAuthTokenMemory,
  registerUnauthorizedHandler,
  setAuthTokenMemory,
} from '@/lib/api/client';
import { hydrateApiOverride } from '@/lib/api/config';
import { authApi } from '@/lib/api/endpoints';

const TOKEN_KEY = 'pb_jwt_token';
const USER_KEY = 'pb_session_user';
const SECURE_STORE_OPTIONS: SecureStore.SecureStoreOptions = {
  keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY,
};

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

interface AuthContextValue {
  user: SessionUser | null;
  isHydrated: boolean;
  login: (dto: LoginDTO) => Promise<SessionUser>;
  registrar: (dto: RegistroDTO) => Promise<SessionUser>;
  logout: () => Promise<void>;
  /** Autoexclusão (LGPD): anonimiza a conta no servidor e encerra a sessão local. */
  excluirConta: (senha: string) => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

async function storageSet(key: string, value: string) {
  if (Platform.OS === 'web') {
    window.sessionStorage.setItem(key, value);
    return;
  }
  await SecureStore.setItemAsync(key, value, SECURE_STORE_OPTIONS);
}

async function storageGet(key: string): Promise<string | null> {
  if (Platform.OS === 'web') {
    return window.sessionStorage.getItem(key);
  }
  return SecureStore.getItemAsync(key);
}

async function storageRemove(key: string) {
  if (Platform.OS === 'web') {
    window.sessionStorage.removeItem(key);
    return;
  }
  await SecureStore.deleteItemAsync(key);
}

function toSessionUser(res: LoginResponseDTO): SessionUser {
  return {
    id: res.id,
    nome: res.nome,
    email: res.email,
    role: res.role,
  };
}

export function getRoleLabel(role: Role): string {
  if (role === 'ROLE_GESTOR') return 'Gestor';
  if (role === 'ROLE_BARBEIRO') return 'Barbeiro';
  return 'Cliente';
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<SessionUser | null>(null);
  const [isHydrated, setIsHydrated] = useState(false);

  const persistSession = useCallback(
    async (res: LoginResponseDTO) => {
      const sessionUser = toSessionUser(res);
      queryClient.clear();
      setAuthTokenMemory(res.token);
      setUser(sessionUser);
      await Promise.all([
        storageSet(TOKEN_KEY, res.token),
        storageSet(USER_KEY, JSON.stringify(sessionUser)),
      ]);
      return sessionUser;
    },
    [queryClient],
  );

  const logout = useCallback(async () => {
    if (getAuthTokenMemory()) {
      try {
        await authApi.logout();
      } catch {
        // best-effort: revoga no servidor quando online
      }
    }
    setAuthTokenMemory(null);
    setUser(null);
    queryClient.clear();
    await Promise.all([storageRemove(TOKEN_KEY), storageRemove(USER_KEY)]);
  }, [queryClient]);

  const excluirConta = useCallback(
    async (senha: string) => {
      await authApi.excluirConta(senha);
      // O servidor já revogou todos os tokens: limpa apenas o estado local (sem chamar /logout)
      setAuthTokenMemory(null);
      setUser(null);
      queryClient.clear();
      await Promise.all([storageRemove(TOKEN_KEY), storageRemove(USER_KEY)]);
    },
    [queryClient],
  );

  useEffect(() => {
    registerUnauthorizedHandler(() => {
      setAuthTokenMemory(null);
      setUser(null);
      queryClient.clear();
      void Promise.all([storageRemove(TOKEN_KEY), storageRemove(USER_KEY)]);
    });
  }, [queryClient]);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        await hydrateApiOverride();
        const [savedToken, savedUserRaw] = await Promise.all([
          storageGet(TOKEN_KEY),
          storageGet(USER_KEY),
        ]);
        if (active && savedToken && savedUserRaw) {
          const parsed: unknown = JSON.parse(savedUserRaw);
          if (isValidSessionUser(parsed)) {
            setAuthTokenMemory(savedToken);
            setUser(parsed);
          } else {
            await Promise.all([storageRemove(TOKEN_KEY), storageRemove(USER_KEY)]);
          }
        }
      } catch {
        await Promise.all([storageRemove(TOKEN_KEY), storageRemove(USER_KEY)]);
      } finally {
        if (active) setIsHydrated(true);
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const login = useCallback(
    async (dto: LoginDTO) => {
      const res = await authApi.login(dto);
      return persistSession(res);
    },
    [persistSession],
  );

  const registrar = useCallback(
    async (dto: RegistroDTO) => {
      const res = await authApi.registrar(dto);
      return persistSession(res);
    },
    [persistSession],
  );

  return (
    <AuthContext.Provider value={{ user, isHydrated, login, registrar, logout, excluirConta }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth deve ser usado dentro de AuthProvider.');
  }
  return ctx;
}
