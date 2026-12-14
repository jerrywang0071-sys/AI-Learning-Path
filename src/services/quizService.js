import { apiRequest } from './apiClient.js';

export async function saveQuizAttempt({ jobId, answers }) {
  return apiRequest('/quizzes/attempts', {
    method: 'POST',
    body: JSON.stringify({ jobId, answers })
  });
}

export async function fetchQuizHistory() {
  return apiRequest('/quizzes/history');
}

// 只返回已出题编号和指纹。
export async function fetchIssuedQuestions() {
  return apiRequest('/quizzes/issued');
}
