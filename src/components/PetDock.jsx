import { PetVisual } from './icons'

/**
 * 手机端底部停靠宠物入口：48×48 宠物 + 单条最急需状态；
 * 点击打开宠物 Bottom Sheet，不提供桌面拖拽交互。
 */
export default function PetDock({ petStats, petImage, petMode, onOpen }) {
  const getUrgentNeed = () => {
    if (petStats.isDead) return { label: '宠物已死亡', tone: 'dead' }
    if (petStats.isSick) return { label: '宠物生病了', tone: 'sick' }
    const needs = []
    if (petStats.hunger < 25) needs.push({ label: '饿了', tone: 'warn' })
    if (petStats.thirst < 25) needs.push({ label: '渴了', tone: 'warn' })
    if (petStats.mood < 25) needs.push({ label: '想互动', tone: 'warn' })
    if (petStats.hp < 25) needs.push({ label: 'HP 过低', tone: 'danger' })
    return needs[0] || { label: '状态良好', tone: 'ok' }
  }
  const urgent = getUrgentNeed()

  return (
    <button
      type="button"
      className={'pet-dock ' + urgent.tone}
      onClick={onOpen}
      aria-label={'宠物：' + urgent.label}
    >
      <span className="pet-dock-sprite">
        <PetVisual src={petImage} mode={petMode} state={petStats.isDead ? 'dead' : petStats.isSick ? 'sick' : 'idle'} className="pet-dock-image" alt="Pet" />
      </span>
      <span className="pet-dock-status">{urgent.label}</span>
    </button>
  )
}
