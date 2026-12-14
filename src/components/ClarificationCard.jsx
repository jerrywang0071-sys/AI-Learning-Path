import { useState } from 'react'

/**
 * 主题歧义澄清卡：2–4 个互斥选项 + “都不是”文本入口 + 取消任务。
 * 用户选择后通过 POST /api/ai/jobs/{id}/answers 恢复任务。
 */
export default function ClarificationCard({ clarification, sending, onAnswer, onCancel }) {
  const [customOpen, setCustomOpen] = useState(false)
  const [customText, setCustomText] = useState('')
  const options = Array.isArray(clarification?.options) ? clarification.options.slice(0, 4) : []
  const question = clarification?.question || '需要补充一个会改变学习路径的关键范围。'

  const submitCustom = () => {
    const answer = customText.trim()
    if (!answer) return
    onAnswer(answer)
    setCustomText('')
  }

  return (
    <div className="clarification-card" role="group" aria-label="主题澄清">
      <div className="clarification-header">
        <span className="clarification-kicker">需要确认范围</span>
        <h3 className="clarification-question">{question}</h3>
      </div>
      <div className="clarification-options">
        {options.map((option, index) => (
          <button
            key={index}
            type="button"
            className="clarification-option"
            disabled={sending}
            onClick={() => onAnswer(option)}
          >
            <span className="clarification-option-index">{index + 1}</span>
            <span className="clarification-option-text">{option}</span>
          </button>
        ))}
        {options.length === 0 && (
          <p className="clarification-empty">暂无可选解释，请直接输入你的理解。</p>
        )}
      </div>
      {customOpen ? (
        <div className="clarification-custom">
          <input
            type="text"
            value={customText}
            onChange={(event) => setCustomText(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === 'Enter') submitCustom()
            }}
            placeholder="输入你的主题解释..."
            disabled={sending}
          />
          <button type="button" className="clarification-custom-send" disabled={sending || !customText.trim()} onClick={submitCustom}>
            提交
          </button>
          <button type="button" className="clarification-custom-back" disabled={sending} onClick={() => setCustomOpen(false)}>
            返回
          </button>
        </div>
      ) : (
        <button type="button" className="clarification-none-btn" disabled={sending} onClick={() => setCustomOpen(true)}>
          都不是，我来说明
        </button>
      )}
      <div className="clarification-footer">
        {sending && <span className="clarification-sending">正在提交并恢复生成…</span>}
        <button type="button" className="clarification-cancel" disabled={sending} onClick={onCancel}>
          取消本次生成
        </button>
      </div>
    </div>
  )
}
