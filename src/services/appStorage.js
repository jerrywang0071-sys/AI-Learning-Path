export const STORAGE_KEYS = {
  PET_STATS: 'petStats',
  CONVERSATIONS: 'conversations',
  API_KEY: 'apiKey',
  SETTINGS: 'settings',
  CURRENT_CONVERSATION: 'currentConversation',
  SELECTED_MODEL: 'selectedModel',
  CUSTOM_API_BASE_URL: 'customApiBaseUrl',
  CUSTOM_API_MODEL: 'customApiModel',
  MBTI_TYPE: 'mbtiType',
  POMODORO_COUNT: 'pomodoroCount',
  DAILY_GOAL: 'dailyGoal',
  QUIZ_HISTORY: 'quizHistory',
  PET_IMAGE: 'petImage',
  PET_POSITION: 'petPosition',
  PET_VISUAL_MODE: 'petVisualMode',
  PET_ASSET_ID: 'activeLocalPetAssetId',
  API_BASE_URL: 'apiBaseUrl'
}

export const SESSION_STORAGE_KEYS = {
  ACCESS_TOKEN: 'knowledgePathAccessToken',
  REFRESH_TOKEN: 'knowledgePathRefreshToken',
  USER: 'knowledgePathUser',
  PENDING_LEARNING_PATH_JOB: 'knowledgePathPendingLearningPathJob'
}

const getBrowserStorage = (name) => {
  try {
    return typeof window === 'undefined' ? null : window[name]
  } catch {
    return null
  }
}

const removeKeys = (storage, keys) => {
  if (!storage) return
  keys.forEach((key) => {
    try {
      storage.removeItem(key)
    } catch {
      // Ignore storage failures so reset actions do not crash the UI.
    }
  })
}

export function clearAppStorage() {
  removeKeys(getBrowserStorage('localStorage'), Object.values(STORAGE_KEYS))
  removeKeys(getBrowserStorage('sessionStorage'), Object.values(SESSION_STORAGE_KEYS))
}

export function confirmAndClearAppStorage(message = '确定要清除本应用数据并刷新吗？') {
  if (typeof window !== 'undefined' && !window.confirm(message)) {
    return false
  }
  clearAppStorage()
  if (typeof window !== 'undefined') {
    window.location.reload()
  }
  return true
}
