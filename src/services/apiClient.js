import { SESSION_STORAGE_KEYS, STORAGE_KEYS } from './appStorage.js';

const DEFAULT_API_BASE_URL = '/api';
const API_BASE_URL_KEY = STORAGE_KEYS.API_BASE_URL;
export const SESSION_CLEARED_EVENT = 'knowledgepath:session-cleared';
const LOGIN_REQUIRED_MESSAGE = '登录状态已失效，请重新登录。';
const ACCESS_TOKEN_KEY = SESSION_STORAGE_KEYS.ACCESS_TOKEN;
const REFRESH_TOKEN_KEY = SESSION_STORAGE_KEYS.REFRESH_TOKEN;
const USER_KEY = SESSION_STORAGE_KEYS.USER;
let refreshPromise = null;
let sessionVersion = 0;
let cachedApiBaseUrl = null;

export function getApiBaseUrl() {
  if (cachedApiBaseUrl) {
    return cachedApiBaseUrl;
  }
  cachedApiBaseUrl = resolveApiBaseUrl();
  return cachedApiBaseUrl;
}

function resolveApiBaseUrl() {
  try {
    // Bind an existing login to its original backend, even when another tab changes settings.
    const bound = normalizeApiBaseUrl(sessionStorage.getItem(API_BASE_URL_KEY));
    if (bound && (getAccessToken() || getRefreshToken())) return bound;
    // Old bare strings could be set by URL parameters. Only accept explicit settings.
    const settings = JSON.parse(localStorage.getItem(API_BASE_URL_KEY) || 'null');
    const stored = normalizeApiBaseUrl(settings?.baseUrl);
    if (stored) return stored;
  } catch {
    // Ignore storage failures; fall back to build-time or same-origin API.
  }

  const buildTimeBaseUrl = normalizeApiBaseUrl(import.meta.env?.VITE_API_BASE_URL);
  if (buildTimeBaseUrl) {
    return buildTimeBaseUrl;
  }

  return DEFAULT_API_BASE_URL;
}

function normalizeApiBaseUrl(value) {
  const raw = String(value || '').trim().replace(/\/+$/, '');
  if (!raw) {
    return '';
  }
  if (raw === '/api') return raw;
  try {
    const url = new URL(raw);
    if (url.protocol === 'https:' && url.pathname === '/api'
        && !url.username && !url.password && !url.search && !url.hash) {
      return url.origin + '/api';
    }
  } catch {
    return '';
  }
  return '';
}

export function setApiBaseUrlOverride(value) {
  const normalized = normalizeApiBaseUrl(value);
  if (!normalized && String(value || '').trim()) {
    throw new Error('API 入口必须是 /api 或 https://你的域名/api');
  }
  if (getAccessToken() || getRefreshToken()) {
    throw new Error('请先退出当前账号，再更换 API 入口。');
  }
  sessionVersion++;
  cachedApiBaseUrl = normalized || normalizeApiBaseUrl(import.meta.env?.VITE_API_BASE_URL) || DEFAULT_API_BASE_URL;
  try {
    if (normalized) {
      localStorage.setItem(API_BASE_URL_KEY, JSON.stringify({ baseUrl: normalized }));
    } else {
      localStorage.removeItem(API_BASE_URL_KEY);
    }
  } catch {
    // Ignore storage failures; the in-memory value still applies during this page session.
  }
  return cachedApiBaseUrl;
}

export function getApiHealthUrl() {
  const baseUrl = getApiBaseUrl();
  if (baseUrl.startsWith('/')) {
    return '/actuator/health';
  }
  try {
    const url = new URL(baseUrl);
    url.pathname = url.pathname.replace(/\/api\/?$/i, '/actuator/health');
    url.search = '';
    url.hash = '';
    return url.toString();
  } catch {
    return '/actuator/health';
  }
}

export async function checkApiHealth() {
  const response = await fetch(getApiHealthUrl());
  if (!response.ok) throw new Error(`健康检查失败：HTTP ${response.status}`);
  return response.json();
}

export function getStoredUser() {
  try {
    const raw = sessionStorage.getItem(USER_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function getAccessToken() {
  return sessionStorage.getItem(ACCESS_TOKEN_KEY) || '';
}

export function getRefreshToken() {
  return sessionStorage.getItem(REFRESH_TOKEN_KEY) || '';
}

export function setSession(session) {
  sessionVersion++;
  refreshPromise = null;
  storeSession(session);
}

function storeSession(session) {
  if (!session?.accessToken || !session?.refreshToken || !session?.user) {
    clearSession();
    throw new Error('Invalid session response');
  }
  sessionStorage.setItem(API_BASE_URL_KEY, getApiBaseUrl());
  sessionStorage.setItem(ACCESS_TOKEN_KEY, session.accessToken);
  sessionStorage.setItem(REFRESH_TOKEN_KEY, session.refreshToken);
  sessionStorage.setItem(USER_KEY, JSON.stringify(session.user));
}

export function clearSession() {
  sessionVersion++;
  refreshPromise = null;
  const hadSession = Boolean(getAccessToken() || getRefreshToken() || sessionStorage.getItem(USER_KEY));
  sessionStorage.removeItem(ACCESS_TOKEN_KEY);
  sessionStorage.removeItem(REFRESH_TOKEN_KEY);
  sessionStorage.removeItem(USER_KEY);
  sessionStorage.removeItem(API_BASE_URL_KEY);
  if (hadSession && typeof window !== 'undefined') {
    window.dispatchEvent(new Event(SESSION_CLEARED_EVENT));
  }
}

export async function revokeSession() {
  const version = sessionVersion;
  try {
    await apiRequest('/auth/logout', { method: 'POST' });
  } finally {
    if (version === sessionVersion) clearSession();
  }
}

async function refreshAccessToken(version) {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    return '';
  }

  if (!refreshPromise) {
    refreshPromise = fetch(`${getApiBaseUrl()}/auth/refresh`, {
      method: 'POST',
      redirect: 'error',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken })
    })
      .then(async (response) => {
        const payload = await response.json().catch(() => null);
        if (version !== sessionVersion) throw new Error(LOGIN_REQUIRED_MESSAGE);
        if (!response.ok || payload?.success === false) {
          if (response.status === 401) clearSession();
          const error = new Error(payload?.message || LOGIN_REQUIRED_MESSAGE);
          error.status = response.status;
          throw error;
        }
        const session = payload?.data ?? payload;
        storeSession(session);
        return session.accessToken || '';
      })
      .finally(() => {
        if (version === sessionVersion) refreshPromise = null;
      });
  }

  return refreshPromise;
}

async function fetchApi(path, options, token) {
  const headers = {
    ...(options.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
    ...(options.headers || {})
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  return fetch(`${getApiBaseUrl()}${path}`, {
    ...options,
    redirect: 'error',
    headers
  });
}

async function request(path, options, retryOnUnauthorized, blob) {
  const version = sessionVersion;
  const publicAuth = path.startsWith('/auth/') && path !== '/auth/logout';
  const token = publicAuth ? '' : getAccessToken();
  let response = await fetchApi(path, options, token);
  if (version !== sessionVersion) throw new Error(LOGIN_REQUIRED_MESSAGE);
  if (response.status === 401 && retryOnUnauthorized && !publicAuth) {
    // A slow 401 may arrive after a different request has already rotated the token.
    const refreshedToken = token === getAccessToken() ? await refreshAccessToken(version) : getAccessToken();
    if (version !== sessionVersion) throw new Error(LOGIN_REQUIRED_MESSAGE);
    if (refreshedToken) {
      response = await fetchApi(path, options, refreshedToken);
    }
  }

  const payload = blob && response.ok ? await response.blob() : await response.json().catch(() => null);
  if (version !== sessionVersion) throw new Error(LOGIN_REQUIRED_MESSAGE);
  if (!response.ok || payload?.success === false) {
    if (response.status === 401 && !publicAuth) {
      clearSession();
    }
    const error = new Error(payload?.message || (response.status === 401 ? LOGIN_REQUIRED_MESSAGE : `请求失败：HTTP ${response.status}`));
    error.status = response.status;
    throw error;
  }
  return blob ? payload : payload?.data ?? payload;
}

export function apiRequest(path, options = {}, retryOnUnauthorized = true) {
  return request(path, options, retryOnUnauthorized, false);
}

export function apiBlobRequest(path, options = {}, retryOnUnauthorized = true) {
  return request(path, options, retryOnUnauthorized, true);
}
