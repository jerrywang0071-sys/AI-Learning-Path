export const RETURN_STATE_STORAGE_KEY = 'knowledgePathReturnState';

function getStorage() {
  try {
    return typeof window === 'undefined' ? null : window.sessionStorage;
  } catch {
    return null;
  }
}

/**
 * 外链打开前保存路径恢复提示：记录当前对话、路径、节点与资源索引，
 * 用户从外部页面返回本应用后据此恢复原路径位置。
 */
export function rememberPathReturnState({ conversationId, learningPathId, nodeId, resourceIndex }) {
  const storage = getStorage();
  if (!storage) return null;
  const state = {
    conversationId: conversationId ?? null,
    learningPathId: learningPathId ?? null,
    nodeId: nodeId ?? null,
    resourceIndex: resourceIndex ?? null,
    savedAt: Date.now()
  };
  try {
    storage.setItem(RETURN_STATE_STORAGE_KEY, JSON.stringify(state));
  } catch {
    return null;
  }
  return state;
}

export function loadPathReturnState() {
  const storage = getStorage();
  if (!storage) return null;
  try {
    const raw = storage.getItem(RETURN_STATE_STORAGE_KEY);
    const parsed = raw ? JSON.parse(raw) : null;
    return parsed?.learningPathId ? parsed : null;
  } catch {
    return null;
  }
}

export function consumePathReturnState() {
  const storage = getStorage();
  if (!storage) return null;
  try {
    const state = loadPathReturnState();
    storage.removeItem(RETURN_STATE_STORAGE_KEY);
    return state;
  } catch {
    return null;
  }
}
