export const PET_WIDTH = 92
export const PET_HEIGHT = 112

export function getPetBounds(windowWidth, windowHeight) {
  const margin = 8
  return {
    minX: margin,
    maxX: Math.max(margin, windowWidth - PET_WIDTH - margin),
    minY: margin,
    maxY: Math.max(margin, windowHeight - PET_HEIGHT - margin)
  }
}

export function clampPetPosition(position, bounds) {
  const x = Number.isFinite(position?.x) ? position.x : bounds.maxX
  const y = Number.isFinite(position?.y) ? position.y : bounds.maxY
  return {
    x: Math.min(bounds.maxX, Math.max(bounds.minX, x)),
    y: Math.min(bounds.maxY, Math.max(bounds.minY, y))
  }
}
