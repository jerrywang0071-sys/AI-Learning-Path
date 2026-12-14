import { useState } from 'react'
import { saveQuizAttempt } from '../services/quizService'

// 按题单切换状态，保持服务端的原始顺序，每次只交一份完整答案。
export default function QuizModal(props) {
  if (!props.isOpen) return null
  return <QuizBatch key={props.questions?.[0]?.jobId || 'loading'} {...props} />
}

function QuizBatch({ practiceOnly, onClose, nodeTitle, onQuizPass, onRequestMore, questions, batchRound = 0 }) {
  const [currentQ, setCurrentQ] = useState(0)
  const [answers, setAnswers] = useState([])
  const [result, setResult] = useState(null)
  const [busy, setBusy] = useState('')
  const [error, setError] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const [pendingProgress, setPendingProgress] = useState(false)
  const question = questions?.[currentQ]
  const practice = practiceOnly || question?.custom || batchRound > 0
  const retry = !practice && !result?.passed

  const syncProgress = async (grade) => {
    setBusy('正在保存学习进度…')
    setError('')
    try {
      await onQuizPass(grade.score, grade.total, grade.jobId)
      setPendingProgress(false)
    } catch (err) {
      setPendingProgress(true)
      setError(err.message || '成绩已保存，但进度同步失败。')
    } finally {
      setBusy('')
    }
  }

  const next = async () => {
    if (busy || answers[currentQ] == null) return
    if (currentQ < questions.length - 1) {
      setCurrentQ(currentQ + 1)
      return
    }
    setSubmitted(true)
    setBusy('正在交卷…')
    setError('')
    try {
      const grade = await saveQuizAttempt({ jobId: question.jobId, answers })
      setResult(grade)
      if (grade.passed) await syncProgress(grade)
    } catch (err) {
      setError(err.message || '交卷失败，请重试。')
    } finally {
      setBusy('')
    }
  }

  const requestMore = async () => {
    setBusy('正在生成新题…')
    setError('')
    try {
      await onRequestMore({ batchRound: retry ? 0 : batchRound + 1 })
    } catch (err) {
      setError(err.message || '出题失败，请重试。')
    } finally {
      setBusy('')
    }
  }

  return (
    <>
      <div className="modal-overlay active" onClick={busy ? undefined : onClose}></div>
      <div className="quiz-modal" role="dialog" aria-label="知识测验">
        {!question ? (
          <div className="quiz-loading">
            <div className="loading-spinner"></div>
            <p>正在为「{nodeTitle}」生成题目…</p>
          </div>
        ) : result ? (
          <div className="quiz-result">
            <h3>{practice ? '练习完成' : result.passed ? '测验通过' : '测验未通过'}</h3>
            <div className="quiz-score">
              <span className="quiz-score-num">{result.score}/{result.total}</span>
            </div>
            {question.custom ? (
              <p className="quiz-score-desc">自定义模型仅供练习。要解锁后续节点，请切换到平台支持的模型。</p>
            ) : practiceOnly ? (
              <p className="quiz-score-desc">提交项目成果并通过验收后，才能解锁后续任务。</p>
            ) : retry ? (
              <p className="quiz-score-desc">答对至少 2 题即可通过。复习解析后可以重新测验。</p>
            ) : null}
            {result.questions.map((q, i) => (
              <details key={i} className="quiz-explanation" style={{ textAlign: 'left' }}>
                <summary>第 {i + 1} 题 · {result.answers[i] === q.answer ? '正确' : '错误'} · 查看解析</summary>
                <p>{q.question}</p>
                <p>你的选择　{'ABCD'[result.answers[i]]}　{q.options[result.answers[i]]}</p>
                <p>正确答案　{'ABCD'[q.answer]}　{q.options[q.answer]}</p>
                {typeof q.explanation === 'string' && <p>{q.explanation}</p>}
              </details>
            ))}
            {error && <p role="alert">{error}</p>}
            {busy ? <p role="status">{busy}</p> : (
              <div className="quiz-continue-actions">
                {pendingProgress ? (
                  <button className="quiz-next-btn" onClick={() => syncProgress(result)}>重新同步进度</button>
                ) : onRequestMore && (
                  <button className="quiz-next-btn" onClick={requestMore}>{retry ? '重新测验' : '继续练习'}</button>
                )}
                <button className="quiz-close-btn" onClick={onClose}>结束</button>
              </div>
            )}
          </div>
        ) : (
          <>
            <div className="quiz-header">
              <h3>{practice ? '知识练习' : '知识测验'}</h3>
              <span className="quiz-progress">{currentQ + 1}/{questions.length}</span>
              <button className="close-btn" disabled={!!busy} onClick={onClose}>×</button>
            </div>
            {question.custom && <p className="quiz-score-desc">自定义模型仅供练习，本次成绩不能用于通关。</p>}
            <div className="quiz-question"><p>{question.question}</p></div>
            <div className="quiz-options">
              {question.options.map((option, index) => (
                <button
                  key={index}
                  className="quiz-option-btn"
                  aria-pressed={answers[currentQ] === index}
                  style={answers[currentQ] === index ? { borderColor: 'var(--primary)' } : undefined}
                  onClick={() => setAnswers([...answers.slice(0, currentQ), index])}
                  disabled={submitted}
                >
                  <span className="quiz-option-letter">{'ABCD'[index]}</span>
                  <span>{option}</span>
                </button>
              ))}
            </div>
            {error && <p role="alert">{error}</p>}
            <button className="quiz-next-btn" disabled={!!busy || answers[currentQ] == null} onClick={next}>
              {busy || (currentQ < questions.length - 1 ? '下一题 →' : submitted ? '重新提交' : '交卷并查看解析')}
            </button>
          </>
        )}
      </div>
    </>
  )
}
