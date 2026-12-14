import { useState, useEffect } from 'react'
import { ArrowBackIcon } from './icons'
import { MBTI_SIMPLE, MBTI_PRECISE, MBTI_STYLE_MAP } from '../data/mbti'

export default function MBTITestPanel({ isOpen, onClose, mbtiType, onMbtiComplete, onMbtiSave }) {
  const [mode, setMode] = useState(null)
  const [currentQ, setCurrentQ] = useState(0)
  const [answers, setAnswers] = useState({})
  const [retryDims, setRetryDims] = useState([])   // 未确定的维度列表
  const [retryIndex, setRetryIndex] = useState(0)  // 当前补充题索引
  const [completedType, setCompletedType] = useState(null)

  const dims = ['EI', 'SN', 'TF', 'JP']
  const dimNames = { 'EI': '外向/内向', 'SN': '感觉/直觉', 'TF': '思考/情感', 'JP': '判断/感知' }

  const calcMbti = (ans) => {
    return dims.map(dim => {
      const votes = ans[dim] || []
      const validVotes = votes.filter(v => v !== null)
      if (validVotes.length === 0) return null // 未确定
      const a = validVotes.filter(v => v === dim[0]).length
      const b = validVotes.filter(v => v === dim[1]).length
      if (a === b) return null
      return a >= b ? dim[0] : dim[1]
    })
  }

  const getUnresolved = (ans) => {
    const result = calcMbti(ans)
    return dims.filter((_, i) => result[i] === null)
  }

  const questions = mode === 'simple' ? MBTI_SIMPLE : MBTI_PRECISE

  const retryQuestions = {
    'EI': { question: '你更倾向于如何获取能量？（请至少选一个）', options: [
      { text: '与人交流互动让我精力充沛', value: 'E', icon: '🗣️' },
      { text: '独处思考让我恢复能量', value: 'I', icon: '📖' }
    ]},
    'SN': { question: '你更相信哪种信息？（请至少选一个）', options: [
      { text: '亲眼所见、亲身经历的事实', value: 'S', icon: '🔍' },
      { text: '直觉、灵感和理论可能性', value: 'N', icon: '💡' }
    ]},
    'TF': { question: '做决定时你更依赖？（请至少选一个）', options: [
      { text: '逻辑分析和客观原则', value: 'T', icon: '🧠' },
      { text: '个人价值观和对人的影响', value: 'F', icon: '❤️' }
    ]},
    'JP': { question: '你更习惯哪种生活方式？（请至少选一个）', options: [
      { text: '有计划、有条理、喜欢确定性', value: 'J', icon: '📋' },
      { text: '灵活随性、享受 spontaneity', value: 'P', icon: '🎯' }
    ]}
  }

  const handleAnswer = (dimension, value) => {
    const newAnswers = { ...answers, [dimension]: [...(answers[dimension] || []), value] }
    setAnswers(newAnswers)
    if (currentQ < questions.length - 1) {
      setCurrentQ(currentQ + 1)
    } else {
      // 主测试完成，检查未确定维度
      const unresolved = getUnresolved(newAnswers)
      if (unresolved.length > 0) {
        setRetryDims(unresolved)
        setRetryIndex(0)
      } else {
        const type = calcMbti(newAnswers).join('')
        setCompletedType(type)
        onMbtiComplete(type)
        setCurrentQ(0)
      }
    }
  }

  const handleRetryAnswer = (dim, value) => {
    const newAnswers = { ...answers, [dim]: [...(answers[dim] || []), value] }
    setAnswers(newAnswers)
    if (retryIndex < retryDims.length - 1) {
      setRetryIndex(retryIndex + 1)
    } else {
      const unresolved = getUnresolved(newAnswers)
      if (unresolved.length > 0) {
        setRetryDims(unresolved)
        setRetryIndex(0)
      } else {
        const type = calcMbti(newAnswers).join('')
        setCompletedType(type)
        onMbtiComplete(type)
        setCurrentQ(0)
        setRetryDims([])
      }
    }
  }

  const handleBack = () => {
    if (currentQ > 0) {
      setCurrentQ(currentQ - 1)
      const dim = questions[currentQ - 1].dimension
      setAnswers(prev => {
        const arr = [...(prev[dim] || [])]
        arr.pop()
        return { ...prev, [dim]: arr }
      })
    }
  }

  const handleReset = () => {
    setMode(null); setCurrentQ(0); setAnswers({}); setRetryDims([]); setRetryIndex(0); setCompletedType(null);
  }

  const handleRestart = () => {
    setMode(null); setCurrentQ(0); setAnswers({}); setRetryDims([]); setRetryIndex(0); setCompletedType(null);
    onMbtiComplete(null);
  }

  useEffect(() => {
    if (!isOpen) { handleReset(); }
  }, [isOpen])

  if (!isOpen) return null

  // 模式选择
  if (!mode) {
    return (
      <>
        <div className="modal-overlay active" onClick={onClose}></div>
        <div className="mbti-panel">
          <div className="mbti-header">
            <button className="settings-back-btn" onClick={onClose}><ArrowBackIcon /></button>
            <h3>MBTI人格测试</h3>
          </div>
          <div className="mbti-mode-select">
            <p className="mbti-mode-intro">选择测试模式，了解你的学习风格偏好</p>
            <button className="mbti-mode-btn" onClick={() => setMode('simple')}>
                <span className="mode-icon">⚡</span>
                <div className="mode-info">
                  <span className="mode-name">简易测试</span>
                  <span className="mode-desc">12道题，约5分钟，快速了解学习风格</span>
                </div>
                <span className="mode-arrow">→</span>
              </button>
            <button className="mbti-mode-btn" onClick={() => setMode('precise')}>
                <span className="mode-icon">🎯</span>
                <div className="mode-info">
                  <span className="mode-name">精确测试</span>
                  <span className="mode-desc">24道题，约10分钟，更稳定地分析人格类型</span>
                </div>
              <span className="mode-arrow">→</span>
            </button>
            {mbtiType && (
              <div className="mbti-current">
                <span>当前类型：</span>
                <span className="mbti-badge-inline">{mbtiType}</span>
              </div>
            )}
          </div>
        </div>
      </>
    )
  }

  // 补充题阶段：强制回答未确定的维度
  if (retryDims.length > 0) {
    const dim = retryDims[retryIndex]
    const rq = retryQuestions[dim]
    const result = calcMbti(answers)

    return (
      <>
        <div className="modal-overlay active" onClick={onClose}></div>
        <div className="mbti-panel">
          <div className="mbti-header">
            <h3>⚠️ 补充确认</h3>
            <span className="mbti-progress">{retryIndex + 1}/{retryDims.length}</span>
          </div>
          <div className="mbti-unresolved-notice">
            <p>以下维度尚未确定，请做出明确选择：</p>
            <div className="mbti-dim-status">
              {dims.map(d => (
                <span key={d} className={'dim-chip ' + (result[dims.indexOf(d)] ? 'resolved' : 'unresolved')}>
                  {d}: {result[dims.indexOf(d)] || '?'}
                </span>
              ))}
            </div>
          </div>
          <div className="mbti-question">
            <p className="mbti-q-text">{rq.question}</p>
            <p className="mbti-dim-label">{dimNames[dim]}（{dim}）</p>
            <div className="mbti-options">
              {rq.options.map((opt, i) => (
                <button key={i} className="mbti-option-btn" onClick={() => handleRetryAnswer(dim, opt.value)}>
                  <span className="mbti-option-icon">{opt.icon}</span>
                  <span className="mbti-option-text">{opt.text}</span>
                </button>
              ))}
            </div>
          </div>
        </div>
      </>
    )
  }

  const q = questions[currentQ]
  const progress = ((currentQ + 1) / questions.length) * 100

  return (
    <>
      <div className="modal-overlay active" onClick={onClose}></div>
      <div className="mbti-panel">
        <div className="mbti-header">
          <button className="settings-back-btn" onClick={() => { if (mbtiType && currentQ === 0) { onClose(); } else { onClose(); } }}>
            <ArrowBackIcon />
          </button>
          <h3>{mode === 'simple' ? '简易' : '精确'}测试</h3>
          <span className="mbti-progress">{currentQ + 1}/{questions.length}</span>
        </div>
        <div className="mbti-progress-bar">
          <div className="mbti-progress-fill" style={{width: progress + '%'}}></div>
        </div>

        {completedType ? (
          <div className="mbti-result">
            <div className="mbti-type-badge">{completedType}</div>
            <p className="mbti-type-desc">
              {MBTI_STYLE_MAP[completedType[0]].style} + {MBTI_STYLE_MAP[completedType[1]].style} + {MBTI_STYLE_MAP[completedType[2]].style} + {MBTI_STYLE_MAP[completedType[3]].style}
            </p>
            <p className="mbti-type-hint">系统将根据你的人格类型推荐最适合的学习资源风格</p>
            <div className="mbti-result-actions">
              <button className="mbti-save-btn" onClick={() => onMbtiSave && onMbtiSave(completedType)}>💾 保存测试</button>
              <button className="mbti-retake-btn" onClick={handleRestart}>🔄 重新测试</button>
            </div>
          </div>
        ) : (
          <div className="mbti-question">
            <p className="mbti-q-text">{q.question}</p>
            <div className="mbti-options">
              {q.options.map((opt, i) => (
                <button key={i} className={'mbti-option-btn' + (opt.value === null ? ' unsure' : '')} onClick={() => handleAnswer(q.dimension, opt.value)}>
                  <span className="mbti-option-icon">{opt.icon}</span>
                  <span className="mbti-option-text">{opt.text}</span>
                </button>
              ))}
            </div>
            {currentQ > 0 && (
              <button className="mbti-back-btn" onClick={handleBack}>返回上一题</button>
            )}
          </div>
        )}
      </div>
    </>
  )
}
