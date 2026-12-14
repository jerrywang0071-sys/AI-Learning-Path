import { useEffect, useMemo, useState } from 'react'
import { normalizePetAction, PET_ACTIONS, PET_ATLAS } from '../utils/petAtlas'

export const DEFAULT_PET_IMAGE = '/default-pet-atlas.png'
export const DEFAULT_PET_VISUAL_MODE = 'petdex'

export default function PetSprite({
  src,
  mode = DEFAULT_PET_VISUAL_MODE,
  action = 'idle',
  facing = 1,
  className = '',
  alt = 'Pet'
}) {
  const [frame, setFrame] = useState(0)
  const [imgError, setImgError] = useState(false)
  const normalizedAction = normalizePetAction(action, facing)
  const animation = PET_ACTIONS[normalizedAction]
  const visualSrc = src || DEFAULT_PET_IMAGE
  const reduceMotion = typeof window !== 'undefined'
    && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

  useEffect(() => {
    setFrame(0)
  }, [normalizedAction, visualSrc])

  useEffect(() => {
    if (mode !== 'petdex') return undefined
    setImgError(false)
    const image = new Image()
    image.onload = () => setImgError(false)
    image.onerror = () => setImgError(true)
    image.src = visualSrc
    return () => {
      image.onload = null
      image.onerror = null
    }
  }, [mode, visualSrc])

  useEffect(() => {
    if (mode !== 'petdex' || reduceMotion) return undefined
    const timer = setTimeout(() => {
      setFrame(current => (current + 1) % animation.durations.length)
    }, animation.durations[frame])
    return () => clearTimeout(timer)
  }, [animation, frame, mode, reduceMotion])

  const style = useMemo(() => ({
    backgroundImage: `url("${visualSrc}")`,
    backgroundSize: `${PET_ATLAS.columns * 100}% ${PET_ATLAS.rows * 100}%`,
    backgroundPosition: `${(frame / (PET_ATLAS.columns - 1)) * 100}% ${(animation.row / (PET_ATLAS.rows - 1)) * 100}%`
  }), [animation.row, frame, visualSrc])

  if (mode === 'petdex') {
    if (imgError) {
      return (
        <span className={`${className} petdex-sprite petdex-sprite-fallback`} role="img" aria-label={alt}>
          宠物
        </span>
      )
    }
    return <div className={`${className} petdex-sprite`} role="img" aria-label={alt} style={style} />
  }
  if (imgError) {
    return <span className={className} role="img" aria-label={alt}>宠物</span>
  }
  return <img src={visualSrc} alt={alt} className={className} draggable="false" onError={() => setImgError(true)} />
}

