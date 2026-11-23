import Constants from 'expo-constants';
import * as SecureStore from 'expo-secure-store';
import { Platform } from 'react-native';

const CUSTOM_API_KEY = 'pb_custom_api_url';
let runtimeApiOverride: string | null = null;

function stripTrailingSlash(url: string): string {
  return url.replace(/\/+$/, '');
}

function validateApiUrl(raw: string, requireHttps: boolean): string {
  const cleaned = stripTrailingSlash(raw.trim());
  let parsed: URL;
  try {
    parsed = new URL(cleaned);
  } catch {
    throw new Error('URL da API inválida. Informe um endereço completo (ex.: https://api.seudominio.com/api).');
  }
  if (requireHttps) {
    if (parsed.protocol !== 'https:') {
      throw new Error('Em produção, a URL da API deve utilizar obrigatoriamente HTTPS.');
    }
  } else if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error('Protocolo inválido. Use http:// ou https://.');
  }
  return cleaned;
}

function getExpoHostIp(): string | null {
  if (!__DEV__) return null;
  const hostUri =
    Constants.expoConfig?.hostUri ??
    (Constants as unknown as { manifest2?: { extra?: { expoGo?: { debuggerHost?: string } } } })
      .manifest2?.extra?.expoGo?.debuggerHost;

  if (!hostUri) return null;
  const host = hostUri.split(':')[0];
  if (!host || host === 'localhost' || host === '127.0.0.1') return null;
  return host;
}

export function getDefaultApiBaseUrl(): string {
  const envUrl = process.env.EXPO_PUBLIC_API_URL?.trim();
  if (envUrl) {
    return validateApiUrl(envUrl, !__DEV__);
  }

  if (!__DEV__) {
    throw new Error(
      'EXPO_PUBLIC_API_URL (HTTPS) não configurada para o build de produção.',
    );
  }

  const expoHost = getExpoHostIp();
  if (expoHost) {
    return `http://${expoHost}:8080/api`;
  }

  if (Platform.OS === 'android') {
    return 'http://10.0.2.2:8080/api';
  }
  return 'http://localhost:8080/api';
}

export function getApiBaseUrl(): string {
  if (__DEV__ && runtimeApiOverride) {
    return runtimeApiOverride;
  }
  return getDefaultApiBaseUrl();
}

export async function hydrateApiOverride(): Promise<string> {
  if (!__DEV__ || Platform.OS === 'web') {
    runtimeApiOverride = null;
    return getApiBaseUrl();
  }
  try {
    const saved = await SecureStore.getItemAsync(CUSTOM_API_KEY);
    if (saved && saved.trim()) {
      runtimeApiOverride = validateApiUrl(saved, false);
    }
  } catch {
    runtimeApiOverride = null;
  }
  return getApiBaseUrl();
}

export async function setCustomApiBaseUrl(url: string | null): Promise<string> {
  if (!__DEV__) {
    throw new Error('A alteração manual de servidor está desabilitada em builds de produção.');
  }
  const clean = url?.trim() ? validateApiUrl(url, false) : null;
  runtimeApiOverride = clean;
  if (Platform.OS !== 'web') {
    try {
      if (clean) {
        await SecureStore.setItemAsync(CUSTOM_API_KEY, clean, {
          keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY,
        });
      } else {
        await SecureStore.deleteItemAsync(CUSTOM_API_KEY);
      }
    } catch {
      // ignora erro de persistência
    }
  }
  return getApiBaseUrl();
}
