import axios, { AxiosError } from 'axios';
import type { ApiError } from './types';

export const TOKEN_KEY = 'queueflow.token';

export const http = axios.create({ baseURL: '/api/v1', timeout: 20000 });

http.interceptors.request.use((config) => {
  const token = readToken();
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

http.interceptors.response.use(
  (r) => r,
  (error: AxiosError) => {
    // Expired/invalid token on an authenticated call: drop the session and go to login.
    if (error.response?.status === 401 && readToken() && !error.config?.url?.includes('/auth/login')) {
      clearToken();
      if (!window.location.pathname.startsWith('/login')) window.location.assign('/login?expired=1');
    }
    return Promise.reject(error);
  },
);

export function readToken(): string | null {
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

export function saveToken(token: string) {
  try {
    localStorage.setItem(TOKEN_KEY, token);
  } catch {
    /* storage unavailable: session lasts for this tab only */
  }
}

export function clearToken() {
  try {
    localStorage.removeItem(TOKEN_KEY);
  } catch {
    /* ignore */
  }
}

/** Extracts the backend's error payload (or a sensible fallback) from any thrown value. */
export function apiError(e: unknown): ApiError {
  if (axios.isAxiosError(e)) {
    const data = e.response?.data as Partial<ApiError> | undefined;
    if (data && typeof data === 'object' && data.message) {
      return { status: e.response!.status, code: data.code ?? 'ERROR', message: data.message, fieldErrors: data.fieldErrors };
    }
    if (!e.response) return { status: 0, code: 'NETWORK', message: 'Cannot reach the QueueFlow server. Is the backend running?' };
    return { status: e.response.status, code: 'ERROR', message: `Request failed (${e.response.status})` };
  }
  return { status: 0, code: 'ERROR', message: (e as Error)?.message ?? 'Unexpected error' };
}

export function errorMessage(e: unknown): string {
  const err = apiError(e);
  if (err.fieldErrors && Object.keys(err.fieldErrors).length) {
    return Object.entries(err.fieldErrors).map(([f, m]) => `${f}: ${m}`).join('; ');
  }
  return err.message;
}
