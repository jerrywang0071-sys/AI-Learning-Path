import { MenuIcon, SparkleIcon, TimerIcon, TargetIcon, CoinIcon, PetIcon } from './icons'
import { getDailyGoalProgress } from '../utils/dailyGoal'

export default function TopNav({ onMenuClick, onPetClick, coins, onPomodoro, onOpenLearningStats, pomodoroCount, dailyCompleted, dailyGoal, mbtiType, petImage, petMode, adminMode, onAdminPanel, pomodoroIsRunning, pomodoroTimeLeft, pomodoroIsBreak }) {
  const dailyProgress = getDailyGoalProgress(dailyCompleted, dailyGoal)
  const pomoMin = Math.floor(pomodoroTimeLeft / 60);
  const pomoSec = pomodoroTimeLeft % 60;
  return (
    <nav className="top-nav">
      <button className="nav-btn menu-btn" onClick={onMenuClick}>
        <MenuIcon />
      </button>
      <div className="nav-title" title={adminMode ? '管理员模式已开启' : ''}>
        <SparkleIcon />
        <span>{adminMode ? '👑 知识路径' : '知识路径'}</span>
        {adminMode && <button className="admin-panel-btn" onClick={(e) => { e.stopPropagation(); onAdminPanel(); }} title="管理概览">🔧</button>}
      </div>
      <div className="nav-right">
        <button type="button" className="daily-goal-mini" onClick={onOpenLearningStats} title={'今日目标: ' + dailyProgress.displayedCompleted + '/' + dailyProgress.goal}>
          <div className="daily-goal-bar-mini">
            <div className="daily-goal-fill-mini" style={{width: dailyProgress.percent + '%'}}></div>
          </div>
          <TargetIcon />
        </button>
        <button className="nav-btn pomodoro-nav-btn" onClick={onPomodoro} title="番茄钟" style={{position:'relative'}}>
          <TimerIcon />
          {pomodoroIsRunning && (
            <span className="pomodoro-mini-timer" style={{
              fontSize: 10, fontWeight: 700, color: pomodoroIsBreak ? 'var(--secondary)' : 'var(--primary)',
              position: 'absolute', bottom: 0, left: '50%', transform: 'translateX(-50%)',
              background: 'var(--white)', padding: '0 2px', borderRadius: 3, lineHeight: 1.2
            }}>
              {String(pomoMin).padStart(2,'0')}:{String(pomoSec).padStart(2,'0')}
            </span>
          )}
          {!pomodoroIsRunning && pomodoroCount > 0 && <span className="pomodoro-badge">{pomodoroCount}</span>}
        </button>
        <div className="coins-display">
          <CoinIcon />
          <span>{coins}</span>
        </div>
        <button className="nav-btn pet-btn" onClick={onPetClick}>
          <PetIcon petImage={petImage} petMode={petMode} />
        </button>
      </div>
    </nav>
  )
}
