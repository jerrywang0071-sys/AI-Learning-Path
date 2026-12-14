import { apiRequest } from './apiClient';

export async function saveMbtiResult(type, mode = 'simple', scores = {}) {
  return apiRequest('/mbti/results', {
    method: 'POST',
    body: JSON.stringify({ type, mode, scores })
  });
}
