import { apiRequest } from './apiClient.js';

export async function searchBackendResources(query, mbtiType) {
  const params = new URLSearchParams({ query: query || '' });
  if (mbtiType) {
    params.set('mbti', mbtiType);
  }
  const result = await apiRequest(`/resources/search?${params.toString()}`);
  return (result.resources || []).map(normalizeResourceMetadata);
}

export async function refreshBackendResources(topic) {
  return apiRequest('/resources/refresh', {
    method: 'POST',
    body: JSON.stringify({ topic })
  });
}

export async function loadPersonalResources() {
  const result = await apiRequest('/resources/personal');
  return (result.resources || []).map(normalizeResourceMetadata);
}

export async function savePersonalResource(ticket) {
  if (!ticket) throw new Error('请重新搜索这条资料后再收藏。');
  const saved = await apiRequest('/resources/personal', {
    method: 'POST',
    body: JSON.stringify({ ticket })
  });
  return normalizeResourceMetadata(saved);
}

export async function searchVerifiedVideos(query, mbtiType, limit = 5) {
  const params = new URLSearchParams({ query: query || '', limit: String(limit) });
  if (mbtiType) {
    params.set('mbti', mbtiType);
  }
  const result = await apiRequest(`/resources/videos/search?${params.toString()}`);
  return (result.resources || []).map(normalizeResourceMetadata);
}

const RESOURCE_TYPE_ORDER = { article: 0, video: 1, course: 2 };

/**
 * 文字资源优先：article 排最前，其次 video，最后 course；保持组内原顺序（稳定排序）。
 */
export function sortResourcesTextFirst(resources) {
  return [...(resources || [])].sort((left, right) => {
    const leftOrder = RESOURCE_TYPE_ORDER[left.type] ?? 1;
    const rightOrder = RESOURCE_TYPE_ORDER[right.type] ?? 1;
    return leftOrder - rightOrder;
  });
}

export function canSummarizeResource(resource) {
  if (!resource || resource.type !== 'video') return true;
  return resource.source?.transcriptVerified === true
    && resource.source?.summaryStatus === 'AVAILABLE_FROM_TRANSCRIPT';
}

export function getResourceSummaryUnavailableReason(resource) {
  if (!resource || resource.type !== 'video' || canSummarizeResource(resource)) return '';
  return '该视频没有可验证字幕或转录，不能生成内容总结。';
}

export function getVideoSummaryMeta(resource) {
  if (!resource || resource.type !== 'video') {
    return { status: 'NOT_APPLICABLE', label: '不适用', canSummarize: true, reason: '' };
  }
  const summaryStatus = resource.source?.summaryStatus || 'UNAVAILABLE_NO_TRANSCRIPT';
  const transcriptVerified = resource.source?.transcriptVerified === true;
  if (transcriptVerified && summaryStatus === 'AVAILABLE_FROM_TRANSCRIPT') {
    return { status: summaryStatus, label: '字幕已校验', canSummarize: true, reason: '' };
  }
  if (transcriptVerified && summaryStatus === 'PARTIAL_TRANSCRIPT') {
    return { status: summaryStatus, label: '字幕部分覆盖', canSummarize: true, reason: '仅有部分字幕，摘要可能不完整。' };
  }
  return {
    status: summaryStatus,
    label: '无字幕',
    canSummarize: false,
    reason: getResourceSummaryUnavailableReason(resource)
  };
}

export function formatDuration(seconds) {
  const value = Number(seconds);
  if (!Number.isFinite(value) || value <= 0) return '';
  const minutes = Math.round(value / 60);
  if (minutes < 60) return `${minutes} 分钟`;
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return rest > 0 ? `${hours} 小时 ${rest} 分` : `${hours} 小时`;
}

function normalizeResourceMetadata(resource) {
  const video = resource?.type === 'video';
  return {
    ...resource,
    source: {
      provider: resource?.source?.provider || 'local-verified',
      sourceType: resource?.source?.sourceType || 'legacy',
      evidence: resource?.source?.evidence || resource?.verificationNote || '',
      contentTrusted: resource?.source?.contentTrusted === true,
      transcriptVerified: resource?.source?.transcriptVerified === true,
      summaryStatus: resource?.source?.summaryStatus
        || (video ? 'UNAVAILABLE_NO_TRANSCRIPT' : 'NOT_APPLICABLE')
    }
  };
}

export async function sendResourceFeedback(resourceId, action) {
  if (!resourceId) return null;
  return apiRequest(`/resources/${resourceId}/feedback`, {
    method: 'POST',
    body: JSON.stringify({ action })
  });
}

/**
 * 请求后端基于已验证字幕生成视频摘要。仅在 canSummarizeResource 为真且无
 * 现有摘要时调用；任何失败都会向上抛出明确错误，绝不返回伪造摘要。
 */
export async function requestVideoSummary(resource, aiOptions = {}) {
  if (!resource?.id && !resource?.ticket) {
    throw new Error('请重新搜索这条视频后再生成摘要。');
  }
  const path = resource.id ? `/resources/${resource.id}/summary` : '/resources/summary';
  const result = await apiRequest(path, {
    method: 'POST',
    body: JSON.stringify({
      ticket: resource.id ? undefined : resource.ticket,
      provider: aiOptions.provider || '',
      model: aiOptions.model || '',
      customApiBaseUrl: aiOptions.customApiBaseUrl || '',
      customApiModel: aiOptions.customApiModel || ''
    })
  });
  return normalizeVideoSummary(result);
}

export function normalizeVideoSummary(result) {
  return {
    summary: typeof result?.summary === 'string' ? result.summary : '',
    keyPoints: Array.isArray(result?.keyPoints)
      ? result.keyPoints
          .filter((point) => typeof point === 'string' && point.trim())
          .map((point) => point.trim().slice(0, 300))
          .slice(0, 8)
      : [],
    timestamps: Array.isArray(result?.timestamps)
      ? result.timestamps
          .filter((item) => item && (item.time || item.text))
          .slice(0, 6)
          .map((item) => ({
            time: typeof item?.time === 'string' ? item.time.slice(0, 32) : '',
            text: (typeof item?.text === 'string' ? item.text : String(item?.text || '')).slice(0, 300)
          }))
      : [],
    sanitized: result?.sanitized === true
  };
}

export const VIDEO_SUMMARY_STATUS = {
  IDLE: 'idle',
  LOADING: 'loading',
  READY: 'ready',
  FAILED: 'failed'
};

export function createVideoSummaryState(resource) {
  return {
    status: resource?.summary ? VIDEO_SUMMARY_STATUS.READY : VIDEO_SUMMARY_STATUS.IDLE,
    summary: resource?.summary || '',
    keyPoints: Array.isArray(resource?.keyPoints) ? resource.keyPoints : [],
    terms: Array.isArray(resource?.terms) ? resource.terms : [],
    timestamps: Array.isArray(resource?.timestamps) ? resource.timestamps : [],
    sanitized: false,
    error: ''
  };
}

export function videoSummaryReducer(state, action) {
  switch (action?.type) {
    case 'request':
      return { ...state, status: VIDEO_SUMMARY_STATUS.LOADING, error: '' };
    case 'success':
      return {
        ...state,
        status: VIDEO_SUMMARY_STATUS.READY,
        error: '',
        ...normalizeVideoSummary(action.summary)
      };
    case 'failure':
      return {
        ...state,
        status: VIDEO_SUMMARY_STATUS.FAILED,
        error: action?.error || '摘要生成失败，请稍后重试'
      };
    default:
      return state;
  }
}
