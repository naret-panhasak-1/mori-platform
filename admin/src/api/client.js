import axios from 'axios';
import { isExpiring } from '../utils/jwt.js';
import { cleanParams } from '../utils/format.js';

const STORAGE_KEY = 'mori.auth';

export const tokenStore = {
  get() {
    try {
      return JSON.parse(localStorage.getItem(STORAGE_KEY));
    } catch {
      return null;
    }
  },
  set(session) {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
  },
  clear() {
    localStorage.removeItem(STORAGE_KEY);
  },
};

export const api = axios.create({ baseURL: '/api/v1' });

api.interceptors.request.use((config) => {
  const session = tokenStore.get();
  if (session?.accessToken) {
    config.headers.Authorization = `Bearer ${session.accessToken}`;
  }
  return config;
});

let refreshInFlight = null;

/** Exchanges the refresh token for a new pair. Concurrent callers share one request. */
export function refreshSession() {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      const session = tokenStore.get();
      if (!session?.refreshToken) throw new Error('No refresh token');
      const { data } = await axios.post('/api/v1/auth/refresh', { refreshToken: session.refreshToken });
      tokenStore.set({ accessToken: data.accessToken, refreshToken: data.refreshToken, user: data.user });
      return data.accessToken;
    })().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

/** Returns an access token that is valid for at least the next 30 seconds (used by the WebSocket). */
export async function freshAccessToken() {
  const session = tokenStore.get();
  if (!session?.accessToken) return null;
  return isExpiring(session.accessToken) ? refreshSession() : session.accessToken;
}

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const { config, response } = error;
    const isAuthCall = config?.url?.startsWith('/auth/');
    if (response?.status === 401 && config && !config._retried && !isAuthCall) {
      config._retried = true;
      try {
        const token = await refreshSession();
        config.headers.Authorization = `Bearer ${token}`;
        return api(config);
      } catch {
        tokenStore.clear();
        window.dispatchEvent(new Event('mori:logout'));
      }
    }
    return Promise.reject(error);
  },
);

export const get = (url, params) => api.get(url, { params: cleanParams(params) }).then((r) => r.data);
export const post = (url, body) => api.post(url, body).then((r) => r.data);
export const put = (url, body) => api.put(url, body).then((r) => r.data);
export const del = (url) => api.delete(url).then((r) => r.data);

/** Uploads an image (folder: products | banners | promotions) and resolves to its public URL. */
export function uploadImage(folder, file) {
  const form = new FormData();
  form.append('folder', folder);
  form.append('file', file);
  return api.post('/admin/media', form).then((r) => r.data.url);
}

/** Downloads a file from an authenticated endpoint (for example a report export) and saves it in the browser. */
export async function download(url, params, fallbackName = 'download') {
  const response = await api.get(url, { params: cleanParams(params), responseType: 'blob' });
  const disposition = response.headers?.['content-disposition'] ?? '';
  const match = /filename\*=UTF-8''([^;]+)|filename="?([^";]+)"?/i.exec(disposition);
  const name = match ? decodeURIComponent(match[1] ?? match[2]) : fallbackName;
  const href = URL.createObjectURL(response.data);
  const link = document.createElement('a');
  link.href = href;
  link.download = name;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(href);
}
