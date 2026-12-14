import { apiRequest, getStoredUser, revokeSession, setSession } from './apiClient';

export function currentUserFromSession() {
  return getStoredUser();
}

export async function register(username, password, nickname) {
  const session = await apiRequest('/auth/register', {
    method: 'POST',
    body: JSON.stringify({ username, password, nickname })
  });
  setSession(session);
  return session.user;
}

export async function login(username, password) {
  const session = await apiRequest('/auth/login', {
    method: 'POST',
    body: JSON.stringify({ username, password })
  });
  setSession(session);
  return session.user;
}

export function logout() {
  return revokeSession();
}

export async function saveAiCredential(provider, apiKey, customApiBaseUrl) {
  return apiRequest('/users/me/ai-credentials', {
    method: 'POST',
    body: JSON.stringify({ provider, apiKey, customApiBaseUrl: provider.startsWith('custom') ? customApiBaseUrl : undefined })
  });
}
