import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import axios from 'axios';
import { useQueryClient } from '@tanstack/react-query';
import { authApi } from '../api/endpoints';
import {
  bootstrapSilentRefresh,
  broadcastAuthEvent,
  bumpAuthGeneration,
  registerUnauthorizedHandler,
  resetBootstrapRefresh,
  setAccessToken,
  subscribeAuthEvents,
} from '../api/client';
import type { MeResponse } from '../types/api';

interface AuthContextValue {
  user: MeResponse | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<MeResponse>;
  logout: () => Promise<void>;
  clearLocalSession: (broadcast?: boolean) => void;
  refreshProfile: () => Promise<MeResponse | null>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<MeResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const userRef = useRef<MeResponse | null>(null);
  useEffect(() => {
    userRef.current = user;
  }, [user]);

  // H8, H9.4, M13, A4: Single authoritative local session teardown & cache isolation
  const clearLocalSession = useCallback(
    (broadcast = true) => {
      bumpAuthGeneration();
      setAccessToken(null);
      resetBootstrapRefresh();
      queryClient.cancelQueries();
      queryClient.clear();
      setUser(null);
      if (broadcast) {
        broadcastAuthEvent({ type: 'LOGOUT' });
      }
    },
    [queryClient]
  );

  // M13: Only clear auth state on confirmed 401; preserve session on transient 5xx/network errors
  const refreshProfile = useCallback(async () => {
    try {
      const me = await authApi.getMe();
      setUser(me);
      return me;
    } catch (err) {
      if (axios.isAxiosError(err) && err.response?.status === 401) {
        clearLocalSession(false);
        return null;
      }
      return userRef.current;
    }
  }, [clearLocalSession]);

  useEffect(() => {
    registerUnauthorizedHandler(() => {
      clearLocalSession(false);
    });

    const unsubscribe = subscribeAuthEvents((msg) => {
      if (msg.type === 'LOGOUT') {
        clearLocalSession(false);
      } else if (msg.type === 'TOKEN_REFRESHED') {
        setAccessToken(msg.accessToken);
      } else if (msg.type === 'LOGIN') {
        queryClient.cancelQueries();
        queryClient.clear();
        resetBootstrapRefresh();
        bootstrapSilentRefresh()
          .then((token) => (token ? authApi.getMe() : null))
          .then((me) => setUser(me))
          .catch(() => undefined);
      }
    });

    let active = true;
    (async () => {
      try {
        // C5: Shared StrictMode-safe bootstrap refresh (single POST /api/v1/auth/refresh)
        const token = await bootstrapSilentRefresh();
        if (!active) return;
        if (!token) {
          setAccessToken(null);
          setUser(null);
          return;
        }
        const me = await authApi.getMe();
        if (active) setUser(me);
      } catch {
        if (active) {
          setAccessToken(null);
          setUser(null);
        }
      } finally {
        if (active) setLoading(false);
      }
    })();

    return () => {
      active = false;
      unsubscribe();
    };
  }, [clearLocalSession, queryClient]);

  const login = useCallback(
    async (email: string, password: string) => {
      const res = await authApi.login(email, password);
      bumpAuthGeneration();
      resetBootstrapRefresh();
      queryClient.cancelQueries();
      queryClient.clear();
      setAccessToken(res.accessToken);
      const me = await authApi.getMe();
      setUser(me);
      broadcastAuthEvent({ type: 'LOGIN' });
      return me;
    },
    [queryClient]
  );

  const logout = useCallback(async () => {
    // M13: Invalidate any in-flight refresh immediately before invoking /auth/logout
    bumpAuthGeneration();
    try {
      await authApi.logout();
    } catch {
      // ignore if session already ended
    } finally {
      clearLocalSession(true);
    }
  }, [clearLocalSession]);

  return (
    <AuthContext.Provider value={{ user, loading, login, logout, clearLocalSession, refreshProfile }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
