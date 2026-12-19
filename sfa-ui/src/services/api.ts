import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import type { AuthResponse, ErrorResponse } from '../types/api';

const ACCESS_TOKEN_KEY = 'sfa_access_token';
const REFRESH_TOKEN_KEY = 'sfa_refresh_token';
const USER_KEY = 'sfa_user';

const baseURL = (import.meta.env.VITE_API_BASE_URL ?? '').trim() || undefined;

export const api = axios.create({
  baseURL,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 30_000,
});

let authExpiredHandler: (() => void) | null = null;
let pendingRefresh: Promise<string | null> | null = null;

export function setAuthExpiredHandler(handler: (() => void) | null): void {
  authExpiredHandler = handler;
}

export function getAccessToken(): string | null {
  return sessionStorage.getItem(ACCESS_TOKEN_KEY);
}

export function getRefreshToken(): string | null {
  return sessionStorage.getItem(REFRESH_TOKEN_KEY);
}

export function persistAuthSession(auth: AuthResponse): void {
  sessionStorage.setItem(ACCESS_TOKEN_KEY, auth.accessToken);
  sessionStorage.setItem(REFRESH_TOKEN_KEY, auth.refreshToken);
  sessionStorage.setItem(USER_KEY, JSON.stringify(auth.user));
}

export function getStoredUserJson(): string | null {
  return sessionStorage.getItem(USER_KEY);
}

export function clearAuthSession(): void {
  sessionStorage.removeItem(ACCESS_TOKEN_KEY);
  sessionStorage.removeItem(REFRESH_TOKEN_KEY);
  sessionStorage.removeItem(USER_KEY);
}

api.interceptors.request.use((config) => {
  const token = getAccessToken();
  if (token && !config.url?.startsWith('/api/auth/')) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

async function performTokenRefresh(): Promise<string | null> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    return null;
  }
  try {
    const response = await axios.post<AuthResponse>(
      '/api/auth/refresh',
      { refreshToken },
      { baseURL, headers: { 'Content-Type': 'application/json' } }
    );
    persistAuthSession(response.data);
    return response.data.accessToken;
  } catch {
    clearAuthSession();
    authExpiredHandler?.();
    return null;
  }
}

interface RetryableConfig extends InternalAxiosRequestConfig {
  _retry?: boolean;
}

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ErrorResponse>) => {
    const config = error.config as RetryableConfig | undefined;
    if (
      error.response?.status === 401 &&
      config &&
      !config._retry &&
      !config.url?.startsWith('/api/auth/')
    ) {
      config._retry = true;
      if (!pendingRefresh) {
        pendingRefresh = performTokenRefresh().finally(() => {
          pendingRefresh = null;
        });
      }
      const newToken = await pendingRefresh;
      if (newToken) {
        config.headers.Authorization = `Bearer ${newToken}`;
        return api(config);
      }
    }
    return Promise.reject(error);
  }
);

export function extractApiErrorMessage(error: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (axios.isAxiosError<ErrorResponse>(error)) {
    const data = error.response?.data;
    if (data?.message) {
      if (data.fieldErrors && Object.keys(data.fieldErrors).length > 0) {
        const firstField = Object.values(data.fieldErrors)[0];
        return `${data.message}: ${firstField}`;
      }
      return data.message;
    }
    if (error.response?.status === 429) {
      return 'Too many requests. Please wait a moment and try again.';
    }
    if (error.message) {
      return error.message;
    }
  }
  if (error instanceof Error && error.message) {
    return error.message;
  }
  return fallback;
}
