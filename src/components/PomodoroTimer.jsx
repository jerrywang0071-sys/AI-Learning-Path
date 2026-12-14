import { useState } from 'react'

export default function PomodoroTimer({ isOpen, onClose, timeLeft, isRunning, isBreak, sessions, studyMin, breakMin, onToggle, onReset, onChangeStudy, onChangeBreak }) {
  const [editing, setEditing] = useState(null); // null | 'study' | 'break'
  const [editVal, setEditVal] = useState('');

  const minutes = Math.floor(timeLeft / 60);
  const seconds = timeLeft % 60;
  const totalTime = isBreak ? breakMin * 60 : studyMin * 60;
  const progress = totalTime > 0 ? Math.max(0, ((totalTime - timeLeft) / totalTime) * 100) : 0;

  const startEdit = (type) => {
    if (isRunning) return;
    setEditVal(type === 'study' ? String(studyMin) : String(breakMin));
    setEditing(type);
  };

  const confirmEdit = () => {
    const v = parseInt(editVal, 10);
    if (!isNaN(v) && v > 0 && v <= (editing === 'study' ? 600 : 120) && !isRunning) {
      if (editing === 'study') {
        onChangeStudy(v);
      } else {
        onChangeBreak(v);
      }
    }
    setEditing(null);
  };

  if (!isOpen) return null;

  return (
    <>
      <div className="modal-overlay active" onClick={onClose}></div>
      <div className={'pomodoro-panel ' + (isBreak ? 'break-mode' : '')}>
        <div className="pomodoro-header">
          <h3>{isBreak ? '☕ 休息时间' : '🍅 专注学习'}</h3>
          <button className="close-btn" onClick={onClose}>×</button>
        </div>

        <div className="pomodoro-timer-ring">
          <svg viewBox="0 0 120 120" className="timer-ring-svg">
            <circle cx="60" cy="60" r="54" fill="none" stroke="var(--neutral-200)" strokeWidth="6" />
            <circle
              cx="60" cy="60" r="54"
              fill="none"
              stroke={isBreak ? 'var(--secondary)' : 'var(--primary)'}
              strokeWidth="6"
              strokeLinecap="round"
              strokeDasharray={2 * Math.PI * 54}
              strokeDashoffset={2 * Math.PI * 54 * (1 - progress / 100)}
              transform="rotate(-90 60 60)"
              style={{transition: 'stroke-dashoffset 0.3s'}}
            />
          </svg>
          <div className="timer-display">
            <span className="timer-minutes">{String(minutes).padStart(2, '0')}</span>
            <span className="timer-colon">:</span>
            <span className="timer-seconds">{String(seconds).padStart(2, '0')}</span>
          </div>
        </div>

        <div className="pomodoro-controls">
          <button className={'pomodoro-btn ' + (isRunning ? 'pause' : 'start')} onClick={onToggle}>
            {isRunning ? '⏸ 暂停' : '▶ 开始'}
          </button>
          <button className="pomodoro-btn reset" onClick={onReset}>
            ↺ 重置
          </button>
        </div>

        <div className="pomodoro-settings">
          {/* 专注时间 */}
          <div className="pomodoro-setting-row">
            <span>🍅 专注</span>
            {editing === 'study' ? (
              <input
                className="timer-edit-input"
                type="number" value={editVal}
                onChange={(e) => setEditVal(e.target.value)}
                onBlur={confirmEdit}
                onKeyDown={(e) => { if (e.key === 'Enter') confirmEdit(); }}
                autoFocus min={1} max={600}
              />
            ) : (
              <span className="pomodoro-num" onClick={() => startEdit('study')} title="点击编辑">{studyMin}分钟</span>
            )}
            <div className="pomodoro-quick-presets">
              {[5, 30, 60].map(m => (
                <button key={m} className={'pomodoro-preset-btn ' + (studyMin === m ? 'active' : '')}
                  disabled={isRunning} onClick={() => onChangeStudy(m)}>
                  {m >= 60 ? (m/60)+'h' : m+'m'}
                </button>
              ))}
            </div>
          </div>

          {/* 休息时间 */}
          <div className="pomodoro-setting-row">
            <span>☕ 休息</span>
            {editing === 'break' ? (
              <input
                className="timer-edit-input"
                type="number" value={editVal}
                onChange={(e) => setEditVal(e.target.value)}
                onBlur={confirmEdit}
                onKeyDown={(e) => { if (e.key === 'Enter') confirmEdit(); }}
                autoFocus min={1} max={120}
              />
            ) : (
              <span className="pomodoro-num" onClick={() => startEdit('break')} title="点击编辑">{breakMin}分钟</span>
            )}
            <div className="pomodoro-quick-presets">
              {[1, 5, 10, 15].map(m => (
                <button key={m} className={'pomodoro-preset-btn ' + (breakMin === m ? 'active' : '')}
                  disabled={isRunning} onClick={() => onChangeBreak(m)}>
                  {m}m
                </button>
              ))}
            </div>
          </div>
        </div>

        <div className="pomodoro-stats">
          <span>已完成 {sessions} 个番茄钟</span>
          {isBreak && <span className="break-tag">休息中...</span>}
          {!isBreak && isRunning && <span className="focus-tag">专注中...</span>}
        </div>
        <p className="pomodoro-hint">暂停时点击分钟数可直接输入，预设按钮一键切换</p>
      </div>
    </>
  );
}
