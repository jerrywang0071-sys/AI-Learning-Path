import { apiRequest } from './apiClient.js';

export class AppStateConflictError extends Error {
  constructor(message) {
    super(message || '账号状态已在其他窗口更新，已重新加载最新状态。');
    this.name = 'AppStateConflictError';
    this.status = 409;
  }
}

// 客户端侧修订号与更新序列缓存，用于 expectedRevision / updateSequence 协议。
// 更新请求在模块内串行执行，保证序列单调递增且不接受迟到旧响应。
let clientRevision = null;
let clientUpdateSequence = 0;
let saveChain = Promise.resolve();
let clientGeneration = 0;

function applyServerState(state) {
  if (!state) return state;
  if (Number.isFinite(Number(state.revision))) {
    clientRevision = Number(state.revision);
  }
  if (Number.isFinite(Number(state.updateSequence))) {
    clientUpdateSequence = Math.max(clientUpdateSequence, Number(state.updateSequence));
  }
  return state;
}

function nextSequence() {
  clientUpdateSequence += 1;
  return clientUpdateSequence;
}

export function resetAppStateClient() {
  clientGeneration += 1;
  clientRevision = null;
  clientUpdateSequence = 0;
  saveChain = Promise.resolve();
}

async function performSave(path, body) {
  const sequence = nextSequence();
  try {
    const saved = await apiRequest(path, {
      method: 'PUT',
      body: JSON.stringify({ ...body, expectedRevision: clientRevision, updateSequence: sequence })
    });
    if (Number.isFinite(Number(saved?.updateSequence)) && Number(saved.updateSequence) < sequence) {
      throw new AppStateConflictError('账号状态更新已过期，已忽略旧响应。');
    }
    return applyServerState(saved);
  } catch (error) {
    if (error?.status === 409) {
      throw new AppStateConflictError(error.message);
    }
    throw error;
  }
}

function enqueueSave(path, body) {
  const generation = clientGeneration;
  // Do not send a queued write with a different account's credentials after sign-out.
  const run = () => generation === clientGeneration ? performSave(path, body) : undefined;
  const result = saveChain.then(run, run);
  saveChain = result.then(() => {}, () => {});
  return result;
}

export async function loadAppState() {
  return applyServerState(await apiRequest('/users/me/app-state'));
}

export async function saveAppState(state) {
  return enqueueSave('/users/me/app-state', {
    selectedModel: state.selectedModel || 'deepseek-v4-flash',
    customApiBaseUrl: state.customApiBaseUrl || '',
    customApiModel: state.customApiModel || '',
    mbtiType: state.mbtiType || null,
    dailyGoal: Math.max(1, Math.min(10, Number(state.dailyGoal) || 3))
  });
}

/**
 * 更新当前对话/路径指针。显式传 null 可清除指针，符合后端 navigation 端点语义。
 */
export async function updateAppStateNavigation({ currentConversationId, currentLearningPathId }) {
  return enqueueSave('/users/me/app-state/navigation', {
    currentConversationId: currentConversationId ?? null,
    currentLearningPathId: currentLearningPathId ?? null
  });
}
