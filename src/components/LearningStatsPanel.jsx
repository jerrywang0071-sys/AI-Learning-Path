import { CoinIcon, TargetIcon, TimerIcon } from './icons'
import { getDailyGoalProgress } from '../utils/dailyGoal'

const formatDayLabel = (recordDate) => {
  if (!recordDate) return '--'
  const date = new Date(recordDate + 'T00:00:00')
  if (Number.isNaN(date.getTime())) return '--'
  return `${date.getMonth() + 1}/${date.getDate()}`
}

const getTodayStatus = (dailyCompleted, dailyGoal) => {
  if (dailyCompleted <= 0) return { label: '今日未开始', tone: 'quiet' }
  if (dailyCompleted >= dailyGoal) return { label: '进度良好', tone: 'good' }
  return { label: '需要补一点', tone: 'warm' }
}

export default function LearningStatsPanel({
  isOpen,
  onClose,
  desktop = false,
  onRefresh,
  summary,
  loading,
  dailyCompleted,
  dailyGoal,
  pomodoroCount,
  dailyCoinDelta,
  backendUser
}) {
  const dailyProgress = getDailyGoalProgress(dailyCompleted, dailyGoal)
  const todayStatus = getTodayStatus(dailyProgress.actualCompleted, dailyProgress.goal)
  const records = summary?.records || []
  const maxTrendValue = Math.max(1, ...records.map(record => record.completedNodes + record.pomodoroCount))

  const panelContent = (
    <>
      <header className="learning-stats-header">
        <div>
          <span className="learning-stats-kicker">学习分析</span>
          <h2>近 7 天学习状态</h2>
        </div>
        <button type="button" className="learning-stats-close" onClick={onClose} aria-label="关闭学习统计">×</button>
      </header>

      <div className="learning-stats-today">
        <div>
          <span className={'learning-stats-status ' + todayStatus.tone}>{todayStatus.label}</span>
          <strong>{dailyProgress.displayedCompleted}/{dailyProgress.goal}</strong>
          <span>今日知识点</span>
        </div>
        <div className="learning-stats-ring" style={{ '--daily-percent': `${dailyProgress.percent}%` }}>
          <span>{dailyProgress.percent}%</span>
        </div>
      </div>

      <div className="learning-stats-metrics">
        <div className="learning-stat-tile">
          <TargetIcon />
          <span>完成节点</span>
          <strong>{summary?.totalCompletedNodes ?? dailyCompleted}</strong>
        </div>
        <div className="learning-stat-tile">
          <TimerIcon />
          <span>番茄钟</span>
          <strong>{summary?.totalPomodoroCount ?? pomodoroCount}</strong>
        </div>
        <div className="learning-stat-tile">
          <CoinIcon />
          <span>金币变化</span>
          <strong>{summary?.totalCoinDelta ?? dailyCoinDelta}</strong>
        </div>
        <div className="learning-stat-tile streak">
          <span className="learning-streak-icon">7</span>
          <span>连续学习</span>
          <strong>{summary?.streakDays ?? 0} 天</strong>
        </div>
      </div>

      <div className="learning-trend-section">
        <div className="learning-trend-head">
          <span>每日趋势</span>
          {backendUser && (
            <button type="button" onClick={onRefresh} disabled={loading}>
              {loading ? '刷新中' : '刷新'}
            </button>
          )}
        </div>
        {!backendUser ? (
          <p className="learning-stats-empty">本机数据服务连接后可查看近 7 天历史趋势。</p>
        ) : loading && records.length === 0 ? (
          <p className="learning-stats-empty">正在加载学习统计...</p>
        ) : records.length === 0 && !loading ? (
          <p className="learning-stats-empty">暂无历史记录，完成知识点或番茄钟后会自动出现。</p>
        ) : (
          <div className="learning-trend-bars" aria-label="近 7 天学习趋势">
            {records.map((record, index) => {
              const trendValue = record.completedNodes + record.pomodoroCount
              return (
                <div className="learning-trend-day" key={record.recordDate || `record-${index}`}>
                  <div className="learning-trend-bar-shell">
                    <span
                      className={record.active ? 'active' : ''}
                      style={{ height: `${Math.max(8, Math.round((trendValue / maxTrendValue) * 100))}%` }}
                    ></span>
                  </div>
                  <strong>{record.completedNodes}</strong>
                  <small>{formatDayLabel(record.recordDate)}</small>
                </div>
              )
            })}
          </div>
        )}
      </div>
    </>
  )

  if (desktop) {
    return (
      <section className="learning-stats-panel learning-stats-desktop" aria-label="学习统计">
        {panelContent}
      </section>
    )
  }

  return (
    <>
      <div className={'learning-stats-overlay ' + (isOpen ? 'active' : '')} onClick={onClose}></div>
      {isOpen && (
        <section className="learning-stats-panel" aria-label="学习统计">
          {panelContent}
        </section>
      )}
    </>
  )
}
