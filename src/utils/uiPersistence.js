export const PET_POSITION_KEY_PREFIX = 'petPosition:'
export const LEFT_RAIL_KEY = 'ui.leftRailCollapsed'
export const RIGHT_RAIL_KEY = 'ui.rightRailCollapsed'

export function readStoredPetPosition(userId, clamp) {
  try {
    const raw = globalThis.localStorage.getItem(PET_POSITION_KEY_PREFIX + (userId || 'guest'))
    if (!raw) {
      return null
    }
    const parsed = JSON.parse(raw)
    if (parsed && Number.isFinite(parsed.x) && Number.isFinite(parsed.y)) {
      return clamp ? clamp(parsed) : parsed
    }
  } catch (error) {
    // 本地位置数据损坏时忽略，回退默认位置
  }
  return null
}

export function persistPetPosition(userId, position) {
  try {
    globalThis.localStorage.setItem(
      PET_POSITION_KEY_PREFIX + (userId || 'guest'),
      JSON.stringify(position)
    )
  } catch (error) {
    // localStorage 不可用时静默失败，仅本次会话生效
  }
}

export function readLocalUiFlag(key, fallback = false) {
  try {
    const raw = globalThis.localStorage.getItem(key)
    return raw === null ? fallback : raw === '1'
  } catch (error) {
    return fallback
  }
}

export function writeLocalUiFlag(key, value) {
  try {
    globalThis.localStorage.setItem(key, value ? '1' : '0')
  } catch (error) {
    // localStorage 不可用时静默失败
  }
}
