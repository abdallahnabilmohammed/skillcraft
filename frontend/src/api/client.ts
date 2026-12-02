import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';
import type { AuthResponse, ProblemDetailError } from '../types/api';

const AUTH_CHANNEL_NAME = 'skillcraft-auth';
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api/v1').replace(/\/+$/, '');

export type AuthBroadcastMessage =
  | { type: 'TOKEN_REFRESHED'; accessToken: string }
  | { type: 'LOGOUT' }
  | { type: 'LOGIN' };

let inMemoryAccessToken: string | null = null;
let refreshPromise: Promise<string | null> | null = null;
let bootstrapPromise: Promise<string | null> | null = null;
let authGeneration = 0;
let onUnauthorizedCallback: (() => void) | null = null;

const authChannel: BroadcastChannel | null =
  typeof window !== 'undefined' && typeof BroadcastChannel !== 'undefined'
    ? new BroadcastChannel(AUTH_CHANNEL_NAME)
    : null;

export function broadcastAuthEvent(message: AuthBroadcastMessage) {
  try {
    authChannel?.postMessage(message);
  } catch {
    // Ignore broadcast failures in restricted browser contexts
  }
}

export function subscribeAuthEvents(handler: (message: AuthBroadcastMessage) => void): () => void {
  if (!authChannel) return () => {};
  const listener = (event: MessageEvent<AuthBroadcastMessage>) => {
    if (event.data && typeof event.data.type === 'string') {
      handler(event.data);
    }
  };
  authChannel.addEventListener('message', listener);
  return () => authChannel.removeEventListener('message', listener);
}

export function bumpAuthGeneration(): number {
  authGeneration += 1;
  return authGeneration;
}

export function resetBootstrapRefresh() {
  bootstrapPromise = null;
}

export function setAccessToken(token: string | null) {
  inMemoryAccessToken = token;
}

export function getAccessToken(): string | null {
  return inMemoryAccessToken;
}

export function registerUnauthorizedHandler(cb: () => void) {
  onUnauthorizedCallback = cb;
}

export const api = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
});

api.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  if (inMemoryAccessToken) {
    config.headers.Authorization = `Bearer ${inMemoryAccessToken}`;
  }
  return config;
});

async function executeRefreshUnderLock(capturedGeneration: number, tokenBeforeLock: string | null): Promise<string | null> {
  const runRefresh = async (): Promise<string | null> => {
    // M13: Discard if logout/login occurred while waiting for lock
    if (capturedGeneration !== authGeneration) {
      return null;
    }
    // A4: If a peer tab refreshed and broadcast a newer token while we waited for the lock, reuse it
    if (inMemoryAccessToken && inMemoryAccessToken !== tokenBeforeLock) {
      return inMemoryAccessToken;
    }
    try {
      const res = await axios.post<AuthResponse>(`${API_BASE_URL}/auth/refresh`, {}, { withCredentials: true });
      if (capturedGeneration !== authGeneration) {
        return null;
      }
      inMemoryAccessToken = res.data.accessToken;
      broadcastAuthEvent({ type: 'TOKEN_REFRESHED', accessToken: res.data.accessToken });
      return inMemoryAccessToken;
    } catch {
      if (capturedGeneration === authGeneration) {
        inMemoryAccessToken = null;
      }
      return null;
    }
  };

  if (typeof navigator !== 'undefined' && navigator.locks?.request) {
    return navigator.locks.request('skillcraft-auth-refresh', runRefresh);
  }
  return runRefresh();
}

export function attemptSilentRefresh(): Promise<string | null> {
  if (!refreshPromise) {
    const capturedGeneration = authGeneration;
    const tokenBeforeLock = inMemoryAccessToken;
    refreshPromise = executeRefreshUnderLock(capturedGeneration, tokenBeforeLock).finally(() => {
      refreshPromise = null;
    });
  }
  return refreshPromise;
}

/**
 * C5: StrictMode-safe startup session bootstrap. Reuses the exact same promise across
 * React StrictMode double-effect mounts and shares deduplication with attemptSilentRefresh().
 */
export function bootstrapSilentRefresh(): Promise<string | null> {
  if (!bootstrapPromise) {
    bootstrapPromise = attemptSilentRefresh();
  }
  return bootstrapPromise;
}

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ProblemDetailError>) => {
    const original = error.config as (InternalAxiosRequestConfig & { _retry?: boolean }) | undefined;
    const status = error.response?.status;
    const url = original?.url ?? '';

    // M2: Include /auth/logout so expired-token logout never triggers a silent refresh
    const skipRefresh =
      url.includes('/auth/login') ||
      url.includes('/auth/refresh') ||
      url.includes('/auth/logout') ||
      url.includes('/auth/register');

    if (status === 401 && original && !original._retry && !skipRefresh) {
      original._retry = true;
      const newToken = await attemptSilentRefresh();
      if (newToken) {
        original.headers.Authorization = `Bearer ${newToken}`;
        return api(original);
      }
      if (onUnauthorizedCallback) {
        onUnauthorizedCallback();
      }
    }

    return Promise.reject(error);
  }
);

export function extractErrorMessage(err: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (axios.isAxiosError<ProblemDetailError>(err)) {
    const data = err.response?.data as (ProblemDetailError & { errors?: Record<string, string> }) | undefined;
    const fieldMap = data?.errors ?? data?.fieldErrors;
    if (fieldMap && Object.keys(fieldMap).length > 0) {
      const firstKey = Object.keys(fieldMap)[0];
      return fieldMap[firstKey];
    }
    if (data?.detail) {
      return data.detail;
    }
    if (data?.title) {
      return data.title;
    }
  }
  if (err instanceof Error && err.message) {
    return err.message;
  }
  return fallback;
}
