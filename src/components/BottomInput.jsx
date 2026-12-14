import { SendIcon } from './icons'
import { BookOpen, Target, Plus } from 'lucide-react'

export default function BottomInput({ inputValue, onInputChange, onSend, disabled, loading, mode, onModeChange, hasPath, onNewConversation }) {
  if (hasPath) {
    return <div className="bottom-input-container">
      <button className="plan-new" type="button" onClick={onNewConversation}>
        <Plus size={17} /> 新建学习对话
      </button>
    </div>
  }
  return (
    <div className="bottom-input-container">
      <div className="plan-mode" role="group" aria-label="学习模式">
        <button type="button" disabled={loading} aria-pressed={mode === 'course'} onClick={() => onModeChange('course')}>
          <BookOpen size={15} /> 学课程
        </button>
        <button type="button" disabled={loading} aria-pressed={mode === 'goal'} onClick={() => onModeChange('goal')}>
          <Target size={15} /> 做项目
        </button>
        <span>{mode === 'goal' ? '按成果规划 · 先选方案' : '按知识点循序学习'}</span>
      </div>
      <div className="input-wrapper">
        <input
          type="text"
          className="message-input"
          aria-label={mode === 'goal' ? '项目目标' : '课程主题'}
          maxLength={160}
          placeholder={mode === 'goal' ? '想做出什么？例如设计一个隔离电源' : '想学什么？例如高等数学函数'}
          value={inputValue}
          onChange={onInputChange}
          onKeyDown={(e) => e.key === 'Enter' && !e.nativeEvent.isComposing && !loading && onSend()}
          disabled={disabled || loading}
        />
        <button
          aria-label={mode === 'goal' ? '规划项目' : '生成课程'}
          className={'send-btn ' + (inputValue.trim() && !disabled && !loading ? 'active' : '') + ' ' + (loading ? 'loading' : '')}
          onClick={onSend}
          disabled={!inputValue.trim() || disabled || loading}
        >
          {loading ? <div className="loading-spinner-small" /> : <SendIcon />}
        </button>
      </div>
    </div>
  )
}
