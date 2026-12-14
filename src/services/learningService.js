import { apiRequest } from './apiClient.js';

export class LearningPathConflictError extends Error {
  constructor(message) {
    super(message || '学习路径已在其他窗口更新，已重新加载最新进度。');
    this.name = 'LearningPathConflictError';
    this.status = 409;
  }
}

export function normalizeLearningPath(path) {
  if (!path) return null;
  return {
    ...path,
    nodes: (path.nodes || []).map((node, index) => ({
      ...node,
      id: node.id || index + 1,
      order: node.order || index + 1,
      status: node.status || (index === 0 ? 'unlocked' : 'locked'),
      viewedResources: node.viewedResources || [],
      resources: node.resources || []
    }))
  };
}

function serializeNodes(path) {
  return (path.nodes || []).map((node, index) => ({
    id: node.id,
    order: node.order || index + 1,
    title: node.title || `Node ${index + 1}`,
    description: node.description || '',
    resources: node.resources || [],
    viewedResources: node.viewedResources || [],
    status: node.status || (index === 0 ? 'unlocked' : 'locked'),
    task: node.task,
    study: node.study,
    resourceWarning: node.resourceWarning || ''
  }));
}

export async function saveLearningPath(sourceJobId) {
  const saved = await apiRequest('/learning-paths', {
    method: 'POST',
    body: JSON.stringify({ sourceJobId })
  });
  return normalizeLearningPath(saved);
}

export async function loadLearningPath(id) {
  if (!id) return null;
  return normalizeLearningPath(await apiRequest(`/learning-paths/${id}`));
}

export async function updateLearningPath(id, path) {
  if (!id || !path) return null;
  const saved = await apiRequest(`/learning-paths/${id}`, {
    method: 'PUT',
    body: JSON.stringify(buildLearningPathUpdateBody(path))
  });
  return normalizeLearningPath(saved);
}

/**
 * 携带 expectedRevision / updateSequence 协议的路径更新。
 * 409 冲突会原样抛出（附带 status），由上层队列决定重新加载。
 */
export async function updateLearningPathWithRevision(id, { path, expectedRevision = null, updateSequence = null }) {
  if (!id || !path) return null;
  const body = buildLearningPathUpdateBody(path);
  if (expectedRevision !== null) body.expectedRevision = expectedRevision;
  if (updateSequence !== null) body.updateSequence = updateSequence;
  const saved = await apiRequest(`/learning-paths/${id}`, {
    method: 'PUT',
    body: JSON.stringify(body)
  });
  return normalizeLearningPath(saved);
}

function buildLearningPathUpdateBody(path) {
  return {
    title: path.title || '',
    description: path.description || '',
    scopeProfile: path.scopeProfile || null,
    goal: path.goal,
    nodes: serializeNodes(path)
  };
}
