import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { authApi } from '../api/api';
import { clearToken, readToken, saveToken } from '../api/client';
import type { AuthResponse, Role, User } from '../api/types';

interface AuthState {
  user: User | null;
  token: string | null;
  loading: boolean;
  signIn: (res: AuthResponse) => void;
  signOut: () => void;
  refreshUser: () => Promise<void>;
  hasRole: (...roles: Role[]) => boolean;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() => readToken());
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState<boolean>(() => !!readToken());

  const refreshUser = useCallback(async () => {
    if (!readToken()) return;
    try {
      setUser(await authApi.me());
    } catch {
      clearToken();
      setToken(null);
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (token && !user) void refreshUser();
  }, [token, user, refreshUser]);

  const signIn = useCallback((res: AuthResponse) => {
    saveToken(res.accessToken);
    setToken(res.accessToken);
    setUser(res.user);
    setLoading(false);
  }, []);

  const signOut = useCallback(() => {
    clearToken();
    setToken(null);
    setUser(null);
  }, []);

  const value = useMemo<AuthState>(
    () => ({
      user, token, loading, signIn, signOut, refreshUser,
      hasRole: (...roles) => !!user && roles.includes(user.role),
    }),
    [user, token, loading, signIn, signOut, refreshUser],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}

export function homePathFor(role?: Role) {
  switch (role) {
    case 'ADMIN': return '/admin';
    case 'STAFF': return '/staff/console';
    default: return '/my';
  }
}
