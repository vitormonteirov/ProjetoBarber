import Constants from 'expo-constants';
import * as SecureStore from 'expo-secure-store';
import { Platform } from 'react-native';

const CUSTOM_API_KEY = 'pb_custom_api_url';
let runtimeApiOverride: string | null = null;

function stripTrailingSlash(url: string): string {
  return url.replace(/\/+$/, '');
}

function getExpoHostIp(): string | null {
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
    return stripTrailingSlash(envUrl);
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
  return runtimeApiOverride || getDefaultApiBaseUrl();
}

export async function hydrateApiOverride(): Promise<string> {
  if (Platform.OS === 'web') return getApiBaseUrl();
  try {
    const saved = await SecureStore.getItemAsync(CUSTOM_API_KEY);
    if (saved && saved.trim()) {
      runtimeApiOverride = stripTrailingSlash(saved.trim());
    }
  } catch {
    // ignora falha de leitura
  }
  return getApiBaseUrl();
}

export async function setCustomApiBaseUrl(url: string | null): Promise<string> {
  const clean = url?.trim() ? stripTrailingSlash(url.trim()) : null;
  runtimeApiOverride = clean;
  if (Platform.OS !== 'web') {
    try {
      if (clean) {
        await SecureStore.setItemAsync(CUSTOM_API_KEY, clean);
      } else {
        await SecureStore.deleteItemAsync(CUSTOM_API_KEY);
      }
    } catch {
      // ignora erro de persistência
    }
  }
  return getApiBaseUrl();
}
