import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import type { LoginRequest, RegisterRequest, UserProfile } from '../types/api';
import {
  clearAuthSession,
  getAccessToken,
  getStoredUserJson,
  setAuthExpiredHandler,
} from '../services/api';
import { authService } from '../services/authService';

interface AuthContextValue {
  user: UserProfile | null;
  isAuthenticated: boolean;
  login: (request: LoginRequest) => Promise<void>;
  register: (request: RegisterRequest) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function loadInitialUser(): UserProfile | null {
  const token = getAccessToken();
  const raw = getStoredUserJson();
  if (!token || !raw) return null;
  try {
    return JSON.parse(raw) as UserProfile;
  } catch {
    clearAuthSession();
    return null;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(loadInitialUser);

  useEffect(() => {
    setAuthExpiredHandler(() => setUser(null));
    return () => setAuthExpiredHandler(null);
  }, []);

  const login = useCallback(async (request: LoginRequest) => {
    const auth = await authService.login(request);
    setUser(auth.user);
  }, []);

  const register = useCallback(async (request: RegisterRequest) => {
    const auth = await authService.register(request);
    setUser(auth.user);
  }, []);

  const logout = useCallback(async () => {
    await authService.logout();
    setUser(null);
  }, []);

  return (
    <AuthContext.Provider value={{ user, isAuthenticated: user !== null, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
