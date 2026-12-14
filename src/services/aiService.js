import { apiRequest, getAccessToken } from './apiClient.js';

export function hasBackendSession() {
  return Boolean(getAccessToken());
}

const sleep = (ms) => new Promise(resolve => setTimeout(resolve, ms));

export class AiJobPendingError extends Error {
  constructor(job) {
    super('AI 生成仍在处理中，完成后会自动保存学习路径。');
    this.name = 'AiJobPendingError';
    this.jobId = job?.id || null;
    this.job = job || null;
    this.recoverable = true;
  }
}

export function isAiJobPendingError(error) {
  return Boolean(error?.recoverable && error?.jobId);
}

export class AiJobNeedsInputError extends Error {
  constructor(job) {
    super(job?.clarification?.question || '需要补充一个会改变学习路径的关键范围。');
    this.name = 'AiJobNeedsInputError';
    this.jobId = job?.id || null;
    this.job = job || null;
    this.clarification = job?.clarification || null;
    this.partialResult = job?.partialResult || null;
    this.needsInput = true;
  }
}

export function isAiJobNeedsInputError(error) {
  return Boolean(error?.needsInput && error?.jobId && error?.clarification);
}

export async function getAiJob(id) {
  return apiRequest(`/ai/jobs/${id}`);
}

export function requestGuidance(action, payload, options = {}, imageDataUrl) {
  const { provider, model, customApiBaseUrl, customApiModel } = options;
  return apiRequest('/ai/guidance', {
    method: 'POST',
    body: JSON.stringify({ action, payload, imageDataUrl, provider, model, customApiBaseUrl, customApiModel })
  });
}

export const AI_PHASE_LABELS = [
  {
    phase: 'SCOPE_DEFINITION',
    label: '理解学习目标',
    hint: '正在确认主题范围与关键前提'
  },
  {
    phase: 'PATH_SKELETON',
    label: '规划知识顺序',
    hint: '正在生成可展示的路径骨架'
  },
  {
    phase: 'RESOURCE_ENRICHMENT',
    label: '筛选文字与字幕资源',
    hint: '正在补全可验证的学习资源'
  },
  {
    phase: 'QUIZ_GENERATION',
    label: '生成初始测验',
    hint: '正在为当前节点准备测验'
  }
];

const AI_PHASE_ORDER = AI_PHASE_LABELS.map(stage => stage.phase);

/**
 * 把 AiJobResponse 的 phase/progress/safeSummary 映射为可展示的四阶段进度。
 * 只消费系统阶段标签，不暴露模型推理。
 */
export function normalizeAiJobProgress(job) {
  const phase = job?.phase || null;
  const progress = Number.isFinite(Number(job?.progress)) ? Math.max(0, Math.min(100, Number(job.progress))) : 0;
  const phaseIndex = AI_PHASE_ORDER.indexOf(phase);
  return {
    phase,
    progress,
    safeSummary: job?.safeSummary || '',
    stages: AI_PHASE_LABELS.map((stage, index) => ({
      ...stage,
      status: phaseIndex === -1
        ? (job?.status === 'SUCCEEDED' ? 'complete' : 'pending')
        : index < phaseIndex ? 'complete' : index === phaseIndex ? 'active' : 'pending'
    })),
    partialResult: job?.partialResult || null,
    clarification: job?.clarification || null
  };
}

export async function answerAiJobClarification(id, answer) {
  return apiRequest(`/ai/jobs/${id}/answers`, {
    method: 'POST',
    body: JSON.stringify({ answer })
  });
}

export async function cancelAiJob(id) {
  return apiRequest(`/ai/jobs/${id}/cancel`, {
    method: 'POST'
  });
}

/**
 * 创建学习路径 AI 任务并立即返回 job（不阻塞等待）。
 * 由界面层接管 NEEDS_INPUT 澄清与四阶段进度轮询。
 */
export async function createLearningPathJob({
  topic,
  goal,
  mbtiType,
  selectedModel,
  customApiBaseUrl,
  customApiModel,
  scopeProfile
}) {
  const job = await apiRequest('/ai/learning-paths', {
    method: 'POST',
    body: JSON.stringify({
      topic,
      goal,
      mbtiType,
      provider: selectedModel,
      model: selectedModel,
      customApiBaseUrl,
      customApiModel,
      scopeProfile
    })
  });
  if (!job?.id) {
    throw new Error('后端 AI 网关没有创建任务，请稍后重试。');
  }
  return job;
}

export async function waitForJob(job, {
  // 与后端 30 分钟请求超时对齐：10 秒一次，最多 180 次。
  maxAttempts = 180,
  intervalMs = 10000,
  getJob = getAiJob
} = {}) {
  if (!job?.id) {
    throw new Error('后端 AI 网关没有创建任务，请稍后重试。');
  }
  let current = job;
  for (let attempt = 0; attempt < maxAttempts; attempt += 1) {
    if (current.status === 'SUCCEEDED') {
      return current.result || null;
    }
    if (current.status === 'FAILED') {
      throw new Error(current.errorMessage || 'AI 生成任务失败，请稍后重试。');
    }
    if (current.status === 'NEEDS_INPUT') {
      throw new AiJobNeedsInputError(current);
    }
    await sleep(intervalMs);
    current = await getJob(job.id);
  }
  throw new AiJobPendingError(current);
}

export async function requestLearningPath({
  topic,
  mbtiType,
  selectedModel,
  customApiBaseUrl,
  customApiModel,
  scopeProfile
}) {
  const job = await apiRequest('/ai/learning-paths', {
    method: 'POST',
    body: JSON.stringify({
      topic,
      mbtiType,
      provider: selectedModel,
      model: selectedModel,
      customApiBaseUrl,
      customApiModel,
      scopeProfile
    })
  });
  const result = await waitForJob(job);
  if (!result?.nodes?.length) {
    throw new Error('后端 AI 网关返回的学习路径缺少知识点，请稍后重试。');
  }
  return result;
}

export async function requestQuiz({
  pathId,
  nodeId,
  selectedModel,
  customApiBaseUrl,
  customApiModel,
  batchRound = 0
}) {
  const job = await apiRequest('/ai/quizzes', {
    method: 'POST',
    body: JSON.stringify({
      pathId,
      nodeId,
      provider: selectedModel,
      model: selectedModel,
      customApiBaseUrl,
      customApiModel,
      batchRound
    })
  });
  const result = await waitForJob(job);
  if (!Array.isArray(result) || result.length !== 3 || result.some(q => !q?.question || q.options?.length !== 4)) {
    throw new Error('后端 AI 网关返回的测验格式无效，请稍后重试。');
  }
  return result.map(q => ({ ...q, jobId: job.id, custom: job.provider === 'custom' }));
}
