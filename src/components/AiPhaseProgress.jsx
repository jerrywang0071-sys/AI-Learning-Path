import { useEffect, useMemo, useState } from 'react'
import { normalizeAiJobProgress } from '../services/aiService'

const TERMINAL_STATUSES = new Set(['SUCCEEDED', 'FAILED', 'CANCELLED'])

function formatElapsed(seconds) {
  const safeSeconds = Math.max(0, Number(seconds) || 0)
  if (safeSeconds < 60) return `${safeSeconds} 秒`
  const minutes = Math.floor(safeSeconds / 60)
  const remainder = safeSeconds % 60
  return remainder ? `${minutes} 分 ${remainder} 秒` : `${minutes} 分钟`
}

export function getScopeItems(scopeProfile) {
  if (!scopeProfile || typeof scopeProfile !== 'object') return []
  const labels = { domain: '领域', software: '工具', version: '版本', scope: '范围' }
  return Object.entries(labels)
    .map(([key, label]) => ({ key, label, value: String(scopeProfile[key] || '').trim() }))
    .filter(item => item.value && item.value !== '不适用')
}

/**
 * AI 阶段进度卡：只消费系统阶段标签（phase/progress/safeSummary/partialResult），
 * 不暴露隐藏推理；失败态保留已完成阶段，提供“重试生成”与“修改主题”。
 */
export default function AiPhaseProgress({ job, errorMessage, startedAt, onRetry, onModifyTopic, onCancel }) {
  const progress = normalizeAiJobProgress(job)
  const failed = job?.status === 'FAILED'
  const running = Boolean(job?.id) && !TERMINAL_STATUSES.has(job?.status)
  const partialNodes = Array.isArray(progress.partialResult?.nodes) ? progress.partialResult.nodes : []
  const scopeItems = useMemo(() => getScopeItems(job?.scopeProfile), [job?.scopeProfile])
  const startTime = useMemo(() => {
    const parsed = Date.parse(startedAt || job?.createdAt || '')
    return Number.isFinite(parsed) ? parsed : Date.now()
  }, [job?.id, job?.createdAt, startedAt])
  const [elapsedSeconds, setElapsedSeconds] = useState(() => Math.floor((Date.now() - startTime) / 1000))

  useEffect(() => {
    setElapsedSeconds(Math.max(0, Math.floor((Date.now() - startTime) / 1000)))
    if (!running) return undefined
    const timer = window.setInterval(() => {
      setElapsedSeconds(Math.max(0, Math.floor((Date.now() - startTime) / 1000)))
    }, 1000)
    return () => window.clearInterval(timer)
  }, [running, startTime])

  return (
    <div className="ai-phase-progress" role="status" aria-live="polite">
      <div className="ai-phase-head">
        <span className="ai-phase-kicker">{failed ? '生成未完成' : 'AI 正在生成学习路径'}</span>
        <strong className="ai-phase-percent">{failed ? '—' : progress.progress + '%'}</strong>
      </div>
      <div className="ai-phase-bar">
        <div
          className={'ai-phase-fill ' + (failed ? 'failed' : '')}
          style={{ width: failed ? '100%' : progress.progress + '%' }}
        ></div>
      </div>
      <ol className="ai-phase-stages">
        {progress.stages.map((stage) => (
          <li
            key={stage.phase}
            className={'ai-phase-stage ' + stage.status + (failed && stage.status === 'active' ? ' error' : '')}
          >
            <span className="ai-phase-icon" aria-hidden="true">
              {failed && stage.status === 'active' ? '!' : stage.status === 'complete' ? '✓' : stage.status === 'active' ? '◌' : '○'}
            </span>
            <span className="ai-phase-label">{stage.label}</span>
            {stage.status === 'active' && !failed && <span className="ai-phase-spinner" aria-hidden="true"></span>}
          </li>
        ))}
      </ol>
      <p className="ai-phase-summary">
        {failed ? (errorMessage || 'AI 生成任务失败，请稍后重试。') : (progress.safeSummary || '正在处理，请稍候…')}
      </p>
      {!failed && (
        <div className="ai-phase-runtime" aria-label="AI 任务运行信息">
          <span>已用时 {formatElapsed(elapsedSeconds)}</span>
          <span>任务会在后台继续，切换页面不会丢失</span>
        </div>
      )}
      {scopeItems.length > 0 && (
        <div className="ai-scope-profile" aria-label="AI 已确认的学习范围">
          <span className="ai-scope-title">本路径范围</span>
          <div className="ai-scope-items">
            {scopeItems.map(item => (
              <span className="ai-scope-item" key={item.key} title={`${item.label}：${item.value}`}>
                <small>{item.label}</small>{item.value}
              </span>
            ))}
          </div>
        </div>
      )}
      {!failed && partialNodes.length > 0 && (
        <div className="ai-partial-preview">
          <div className="ai-partial-head">
            <strong>路径骨架已生成</strong>
            <span className="ai-partial-tag">资源补全中</span>
          </div>
          <ul className="ai-partial-nodes">
            {partialNodes.slice(0, 5).map((node, index) => (
              <li key={node.id || index}>
                <span className="ai-partial-index">#{node.order || index + 1}</span>
                <span className="ai-partial-title">{node.title}</span>
              </li>
            ))}
            {partialNodes.length > 5 && <li className="ai-partial-more">…还有 {partialNodes.length - 5} 个知识点</li>}
          </ul>
        </div>
      )}
      {failed && (
        <div className="ai-phase-actions">
          <button type="button" className="ai-phase-retry" onClick={onRetry}>
            重试生成
          </button>
          <button type="button" className="ai-phase-modify" onClick={onModifyTopic}>
            修改主题
          </button>
        </div>
      )}
      {running && onCancel && (
        <div className="ai-phase-actions ai-phase-running-actions">
          <button type="button" className="ai-phase-cancel" onClick={onCancel}>取消本次生成</button>
        </div>
      )}
    </div>
  )
}
