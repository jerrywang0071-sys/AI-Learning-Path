import { useEffect, useRef, useState } from 'react'
import { Check, X } from 'lucide-react'
import { requestGuidance } from '../services/aiService'
import { LEVEL_NAMES } from '../utils/learningPlan'
import './GoalWizard.css'

const levels = LEVEL_NAMES.slice(1)
const outcomes = ['能识别和举例', '能用自己的话讲明白', '能分析一个新案例', '能独立完成指定任务', '能提出方案并给出验证依据', '能提出改进并用证据比较']
const steps = ['明确目标', '选择路线', '判断起点', '确认计划']
const stateNames = { known: '建议略过', review: '简短复习', unknown: '需要补习', untested: '尚未判断' }

function estimate(question, answer) {
  if (answer === undefined) return 'untested'
  if (answer === -1) return 'unknown'
  return answer === question.answer ? 'known' : 'review'
}

export default function GoalWizard({ topic, aiOptions, previousGoal, onCancel, onStart }) {
  const modal = useRef(null)
  const body = useRef(null)
  const requestId = useRef(0)
  const [step, setStep] = useState(0)
  const [objective, setObjective] = useState(topic || previousGoal?.objective || '')
  const [level, setLevel] = useState(previousGoal?.level || 4)
  const [useHistory, setUseHistory] = useState(true)
  const [comparison, setComparison] = useState(null)
  const [route, setRoute] = useState(previousGoal?.route || '')
  const [background, setBackground] = useState(previousGoal?.background || '')
  const [questions, setQuestions] = useState([])
  const [answers, setAnswers] = useState({})
  const [review, setReview] = useState({})
  const [busy, setBusy] = useState('')
  const [error, setError] = useState('')
  const comparisonFor = useRef('')
  const questionsFor = useRef('')
  const skills = (previousGoal?.completedSkills || []).slice(-24)
  const diagnosis = questions.map((q, i) => ({
    skill: q.skill, state: review[i] && answers[i] === q.answer ? 'review' : estimate(q, answers[i])
  }))
  const target = { objective: objective.trim(), level, completedSkills: useHistory ? skills : [] }
  const plan = { ...target, route: route.trim(), background: background.trim() || '尚不确定' }
  const submitting = step === 3 && !!busy

  useEffect(() => {
    const dialog = modal.current
    dialog.showModal()
    return () => {
      requestId.current++
      dialog.close()
    }
  }, [])

  function go(next) {
    setError('')
    setStep(next)
    body.current.scrollTop = 0
    body.current.focus()
  }

  async function run(message, work) {
    const id = ++requestId.current
    setBusy(message)
    setError('')
    try {
      const result = await work()
      if (requestId.current !== id) return
      if (step === 0) {
        comparisonFor.current = JSON.stringify(target)
        setComparison(result)
        go(1)
      } else if (step === 1) {
        questionsFor.current = JSON.stringify(plan)
        setQuestions(result.questions)
        setAnswers({})
        setReview({})
        go(2)
      }
    } catch (e) {
      if (requestId.current === id) setError(e?.message || '暂时没有收到结果，请重试。')
    } finally {
      if (requestId.current === id) setBusy('')
    }
  }

  function next() {
    if (step === 0 && comparison && comparisonFor.current === JSON.stringify(target)) return go(1)
    if (step === 1 && questions.length && questionsFor.current === JSON.stringify(plan)) return go(2)
    if (step === 0) return run('正在比较可选路线…', () => requestGuidance('explore', target, aiOptions))
    if (step === 1) return run('正在选择关键的先修问题…', () => requestGuidance('diagnose', plan, aiOptions))
    if (step === 2) return go(3)
    return run('正在提交目标…', () => onStart({ ...plan, diagnosis }))
  }

  function skip() {
    // Ignore any late response. A provider may still charge for an in-flight request.
    requestId.current++
    setBusy('')
    if (step === 0) {
      setComparison(null)
      go(1)
    } else {
      setQuestions([])
      go(3)
    }
  }

  const ready = step === 0 ? target.objective && target.objective.length <= 160 : plan.route
  return (
    <dialog className="goal-wizard" ref={modal} aria-labelledby="goal-step"
      onCancel={event => { event.preventDefault(); if (!submitting) onCancel() }}>
      <header>
        <div>
          <span className="gw-kicker">目标学习 · {step + 1} / {steps.length}</span>
          <h2 id="goal-step">{steps[step]}</h2>
        </div>
        <button type="button" aria-label="关闭目标规划" disabled={submitting} onClick={onCancel}><X size={20} /></button>
      </header>
      <div className="gw-progress" aria-hidden="true">
        {steps.map((title, i) => <span key={title} className={i <= step ? 'gw-on' : ''} />)}
      </div>
      <section ref={body} tabIndex={-1} aria-labelledby="goal-step">
        <fieldset disabled={!!busy}>
          {step === 0 && <>
            <label className="gw-label" htmlFor="goal-objective">最后你想独立做成什么？</label>
            <textarea id="goal-objective" rows={3} maxLength={160} value={objective}
              placeholder="例如，能在课堂上画出 Fly-Buck 电路并讲清它和 Buck 的区别。"
              onChange={event => { setObjective(event.target.value); setRoute('') }} />
            <p className="gw-hint">还没想清楚也可以先描述想法。可补充用途、限制或时间。 {objective.length}/160</p>
            <h3>学到什么程度就可以结束？</h3>
            <div className="gw-levels">
              {levels.map((name, i) => (
                <button type="button" key={name} aria-pressed={level === i + 1} onClick={() => setLevel(i + 1)}>
                  L{i + 1} {name}
                </button>
              ))}
            </div>
            <p className="gw-outcome">{outcomes[level - 1]}。最终任务按这个标准验收。</p>
            {skills.length > 0 && <div className="gw-history">
              <label><input type="checkbox" checked={useHistory} onChange={e => setUseHistory(e.target.checked)} />
                参考之前完成的 {skills.length} 项能力</label>
              <p className="gw-hint">{skills.join('、')}。新任务仍需独立验证。</p>
            </div>}
          </>}

          {step === 1 && <>
            <p className="gw-summary">{target.objective} · L{level} {levels[level - 1]}</p>
            {comparison && <div className="gw-list">
              {comparison.routes.map(item => {
                const value = item.name + ' · ' + item.approach
                return <button type="button" className="gw-route" key={item.name}
                  aria-pressed={route === value} onClick={() => setRoute(value)}>
                  <strong>{item.name}{route === value && <Check size={16} />}</strong>
                  <span>{item.approach}</span>
                  <small>取舍 · {item.tradeoff}</small>
                </button>
              })}
            </div>}
            <label htmlFor="goal-route" className="gw-label">{comparison ? '所选路线，可修改或自填' : '你打算怎么做？'}</label>
            <textarea id="goal-route" rows={2} value={route} maxLength={200}
              placeholder="例如，从现成的电路图出发，比较两种拓扑。" onChange={e => setRoute(e.target.value)} />
            <h3>你已经能做到哪些？</h3>
            <div className="gw-choices">
              {[...new Set(['完全没学过', ...(comparison?.backgrounds || []), '尚不确定'])].map(value =>
                <button type="button" key={value} aria-pressed={background === value}
                  onClick={() => setBackground(value)}>{value}</button>)}
            </div>
            <textarea aria-label="你的基础" value={background} rows={2} maxLength={300}
              placeholder="可补充已学内容，留空表示不确定。" onChange={e => setBackground(e.target.value)} />
          </>}

          {step === 2 && <>
            <p className="gw-hint">不计分、不扣奖励。拿不准可选“不知道”，留空的题暂不判断。</p>
            {questions.map((q, i) =>
              <div className="gw-question" key={q.skill}>
                <h3>{i + 1}. {q.question}</h3>
                <div className="gw-list">
                  {q.options.map((option, j) =>
                    <button type="button" key={j} aria-pressed={answers[i] === j}
                      onClick={() => setAnswers({ ...answers, [i]: j })}>{'ABC'[j]}　{option}</button>)}
                  <button type="button" aria-pressed={answers[i] === -1}
                    onClick={() => setAnswers({ ...answers, [i]: -1 })}>不知道，需要先学</button>
                </div>
              </div>)}
          </>}

          {step === 3 && <>
            <p className="gw-summary">{plan.objective}</p>
            <p><b>L{level} {levels[level - 1]}</b> · {outcomes[level - 1]}</p>
            <h3>学习路线</h3>
            <p>{plan.route}</p>
            <h3>起点建议</h3>
            <p className="gw-hint">自评 · {plan.background}</p>
            {!questions.length && <p>本次跳过诊断，按目标和自评规划。</p>}
            {questions.map((q, i) =>
              <div key={q.skill} className="gw-finding">
                <b>{q.skill} · {stateNames[diagnosis[i].state]}</b>
                {answers[i] !== undefined && <>
                  <p>参考答案 {'ABC'[q.answer]} · {q.options[q.answer]}</p>
                  <p className="gw-hint">{q.explanation}</p>
                </>}
                {answers[i] === q.answer && <label>
                  <input type="checkbox" checked={!!review[i]} onChange={e => setReview({ ...review, [i]: e.target.checked })} />
                  我还不熟，保留复习
                </label>}
              </div>)}
          </>}
        </fieldset>
      </section>
      <footer>
        {error && <p role="alert">{error}</p>}
        {busy && <p role="status">{busy}</p>}
        <div className="gw-actions">
          {step > 0 && <button type="button" disabled={!!busy}
            onClick={() => go(step === 3 && !questions.length ? 1 : step - 1)}>上一步</button>}
          {step < 2 && <button type="button" className="gw-link" onClick={skip}
            disabled={!ready}>{step === 0 ? '自己填写路线' : '跳过诊断'}</button>}
          <button type="button" className="gw-primary" onClick={next} disabled={!!busy || !ready}>
            {['比较可选路线', '开始诊断', '查看建议', '生成学习路径'][step]}
          </button>
        </div>
      </footer>
    </dialog>
  )
}
