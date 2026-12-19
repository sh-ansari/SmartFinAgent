import type { AuthResponse, LoginRequest, RegisterRequest } from '../types/api';
import { api, clearAuthSession, getRefreshToken, persistAuthSession } from './api';

export const authService = {
  async register(request: RegisterRequest): Promise<AuthResponse> {
    const { data } = await api.post<AuthResponse>('/api/auth/register', request);
    persistAuthSession(data);
    return data;
  },

  async login(request: LoginRequest): Promise<AuthResponse> {
    const { data } = await api.post<AuthResponse>('/api/auth/login', request);
    persistAuthSession(data);
    return data;
  },

  async logout(): Promise<void> {
    const refreshToken = getRefreshToken();
    try {
      await api.post('/api/auth/logout', refreshToken ? { refreshToken } : {});
    } finally {
      clearAuthSession();
    }
  },
};
