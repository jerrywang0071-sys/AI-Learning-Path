import { useEffect, useRef, useState } from 'react'
import { BookOpen, CheckCircle2, FileText, ImagePlus, Lightbulb, Target } from 'lucide-react'
import { requestGuidance } from '../services/aiService'
import './NodeCoach.css'

const textLimit = 6000

// A file stays in the editor until the learner explicitly sends its contents.
function TextEditor({ label, placeholder, value, setValue, disabled, setReading }) {
  const [error, setError] = useState('')
  async function importText(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setReading(true)
    setError('')
    try {
      if (!/\.(txt|md)$/i.test(file.name) || file.size > textLimit * 4) {
        throw new Error('请选择不超过 6000 字的 TXT 或 Markdown 文本片段。')
      }
      const text = await file.text()
      if (!text.trim() || /[\u0000\uFFFD]/.test(text)) throw new Error('请使用非空的 UTF-8 文本。')
      const combined = value ? value + '\n' + text : text
      if (combined.length > textLimit) throw new Error('合并后超过 6000 字，请手动粘贴关键片段。')
      setValue(combined)
    } catch (err) {
      setError(err.message || '无法读取文件，请直接粘贴文字。')
    } finally {
      setReading(false)
    }
  }
  return (
    <div className="coach-editor">
      <label>
        {label}
        <textarea rows={5} value={value} placeholder={placeholder} maxLength={textLimit}
          disabled={disabled} onChange={event => setValue(event.target.value)} />
      </label>
      <div className="coach-tools">
        <label className="coach-import">
          <FileText size={14} aria-hidden="true" />
          导入 TXT / MD
          <input type="file" accept=".txt,.md" disabled={disabled} onChange={importText} />
        </label>
        <small>{value.length} / {textLimit}</small>
      </div>
      {error && <p role="alert">{error}</p>}
    </div>
  )
}

function ImageAttachment({ image, setImage, disabled, setReading }) {
  const [error, setError] = useState('')
  async function attach(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setError('')
    if (!['image/png', 'image/jpeg'].includes(file.type) || file.size > 2 * 1024 * 1024) {
      setError('请选择不超过 2 MB 的 PNG 或 JPEG 图片。')
      return
    }
    setReading(true)
    try {
      const dataUrl = await new Promise((resolve, reject) => {
        const reader = new FileReader()
        reader.onload = () => resolve(reader.result)
        reader.onerror = reader.onabort = reject
        reader.readAsDataURL(file)
      })
      const preview = new Image()
      preview.src = dataUrl
      await preview.decode()
      setImage(dataUrl)
    } catch {
      setError('无法预览图片，请重新选择。')
    } finally {
      setReading(false)
    }
  }
  return (
    <div className="coach-editor">
      {image ? (
        <div className="coach-tools">
          <img className="coach-preview" src={image} alt="待提交的图片预览" />
          <button type="button" disabled={disabled} onClick={() => setImage(null)}>移除图片</button>
        </div>
      ) : (
        <label className="coach-import">
          <ImagePlus size={14} aria-hidden="true" />附一张 PNG / JPEG（≤ 2 MB）
          <input type="file" accept="image/png,image/jpeg" disabled={disabled} onChange={attach} />
        </label>
      )}
      {error && <p role="alert">{error}</p>}
      <small>提交后，文字和所附图片会发给所选 AI 模型。附图需要支持看图的模型。</small>
    </div>
  )
}

function Lesson({ content, onHelp, onContinue, continueLabel }) {
  const [showAnswer, setShowAnswer] = useState(false)
  return (
    <div className="coach-lesson">
      <small>AI 生成的讲解可能有误，关键结论请对照教材或原始资料。</small>
      <p>{content.explanation}</p>
      <div className="coach-example"><strong>看一个例子</strong><p>{content.example}</p></div>
      <strong>换个情境试一试</strong>
      <p>{content.question}</p>
      {onContinue && (
        <textarea rows={2} aria-label="自查草稿" placeholder="先写下你的想法。草稿仅供自己对照，不会提交。" />
      )}
      <button type="button" aria-expanded={showAnswer} onClick={() => setShowAnswer(!showAnswer)}>
        {showAnswer ? '收起参考解法' : '我想好了，核对解法'}
      </button>
      {showAnswer && <p>{content.answer}</p>}
      {onContinue && (
        <div className="coach-actions">
          <button type="button" onClick={onHelp}>还有疑问</button>
          <button type="button" className="coach-primary" onClick={onContinue}>{continueLabel}</button>
        </div>
      )}
    </div>
  )
}

function Review({ review, onHelp }) {
  return (
    <div className="coach-review" role="status">
      <strong>{review.passed ? 'AI 评阅通过' : '上次评阅还需完善'}</strong>
      {review.checks.map(({ index, met, feedback }) => (
        <div key={index}>
          <strong className={met ? 'coach-met' : 'coach-gap'}>{met ? '已满足' : '待补充'}</strong>
          {' '}{review.criteria[index - 1]}
          <p>{feedback}</p>
          {!met && onHelp && (
            <button type="button" onClick={() => onHelp(review.criteria[index - 1], feedback)}>补习这一项</button>
          )}
        </div>
      ))}
      <p>{review.next}</p>
    </div>
  )
}

function History({ lesson, remedies, review }) {
  if (!lesson && !remedies.length && !review) return null
  return (
    <details className="node-coach">
      <summary>回顾学习记录</summary>
      {review && <Review review={review} />}
      {lesson && <details><summary>AI 讲解与例题</summary><Lesson content={lesson} /></details>}
      {remedies.map((item, i) => (
        <details key={i}><summary>补课 · {item.difficulty}</summary><Lesson content={item} /></details>
      ))}
    </details>
  )
}

export default function NodeCoach(props) {
  const { node, pathTopic } = props
  if (node.status === 'completed') return <History remedies={[]} {...node.study} />
  if (node.status !== 'unlocked') return null
  return <ActiveCoach key={JSON.stringify([pathTopic, node.order, node.title])} {...props} />
}

function ActiveCoach({ node, pathId, pathTopic, scopeProfile, aiOptions, onPassed, onStudyChange }) {
  const { lesson, remedies = [], review } = node.study || {}
  const [panel, setPanel] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [difficulty, setDifficulty] = useState('')
  const [notes, setNotes] = useState('')
  const [submission, setSubmission] = useState('')
  const [noteImage, setNoteImage] = useState(null)
  const [workImage, setWorkImage] = useState(null)
  const [reading, setReading] = useState(false)
  const editorProps = { disabled: busy || reading, setReading }
  const [returnTo, setReturnTo] = useState('review')
  const requestId = useRef(0)
  useEffect(() => () => { requestId.current++ }, [])

  const task = node.task
  const criteria = task?.criteria || ['用自己的话准确解释核心概念', '举出一个新例子并说明判断依据']
  const deliverable = task?.deliverable || '围绕“' + node.title + '”写一段讲解，并用新例子说明如何应用。'
  const suggestions = [...new Set([...(task?.prerequisites || []), ...(lesson?.prerequisites || [])])].slice(0, 5)

  function open(next) {
    setError('')
    if (next === 'remedy' && panel !== 'remedy') setReturnTo(panel === 'lesson' ? 'lesson' : 'review')
    setPanel(next)
  }

  async function request(action) {
    if (busy || reading) return
    const id = ++requestId.current
    const payload = {
      pathId,
      nodeId: node.id,
      topic: pathTopic?.slice(0, 600),
      title: node.title,
      description: node.description?.slice(0, 1500),
      scope: scopeProfile?.scope,
      domain: scopeProfile?.domain,
      level: task?.level,
      deliverable,
      criteria
    }
    if (action === 'review') payload.submission = submission.trim()
    if (action === 'remedy') {
      payload.difficulty = difficulty.trim() || '不知道从哪里开始'
      payload.notes = notes.trim()
      payload.previousExplanation = lesson?.explanation
    }
    setBusy(true)
    setError('')
    try {
      const attachment = action === 'review' ? workImage : action === 'remedy' ? noteImage : null
      const result = await requestGuidance(action, payload, aiOptions, attachment || undefined)
      if (id !== requestId.current) return
      if (action === 'lesson') {
        await onStudyChange({ lesson: result })
      } else if (action === 'remedy') {
        const item = { ...result, difficulty: payload.difficulty }
        await onStudyChange({ remedies: [item, ...remedies].slice(0, 2) })
        setDifficulty('')
        setNotes('')
        setNoteImage(null)
        open('recap')
      } else {
        const verdict = { ...result, criteria }
        if (result.passed === true && result.checks?.length === criteria.length &&
          result.checks.every((check, i) => check.index === i + 1 && check.met === true)) {
          await onPassed(verdict)
        } else {
          await onStudyChange({ review: { ...verdict, passed: false } })
        }
      }
    } catch (err) {
      if (id === requestId.current) setError(err.message || '暂时无法完成，请重试。')
    } finally {
      if (id === requestId.current) setBusy(false)
    }
  }

  const actions = [
    ['lesson', BookOpen, lesson ? '回看讲解' : 'AI 讲解与例题'],
    ['remedy', Lightbulb, '我看不懂'],
    ['review', Target, task ? '提交成果' : '开放任务']
  ]
  return (
    <section className="node-coach" aria-label="节点辅导" onClick={event => event.stopPropagation()}>
      <div className="coach-actions">
        {actions.map(([action, Icon, label]) => {
          const expanded = panel === action || (action === 'remedy' && panel === 'recap')
          const primary = expanded || (!panel && !node.resources?.length && action === 'lesson')
          return (
            <button type="button" key={action} className={primary ? 'coach-primary' : ''}
              aria-expanded={expanded} disabled={busy || reading} onClick={() => {
                open(expanded ? '' : action)
                if (!expanded && action === 'lesson' && !lesson) request('lesson')
              }}>
              <Icon size={15} aria-hidden="true" />{label}
            </button>
          )
        })}
      </div>
      {panel && (
        <div className="coach-body">
          {panel === 'lesson' && lesson && <Lesson content={lesson}
            onHelp={() => open('remedy')} onContinue={() => open('review')} continueLabel="试做任务" />}
          {panel === 'recap' && remedies[0] && (
            <>
              <strong>补课 · {remedies[0].difficulty}</strong>
              <Lesson content={remedies[0]} onHelp={() => open('remedy')} onContinue={() => open(returnTo)}
                continueLabel={returnTo === 'lesson' ? '返回讲解' : '返回任务'} />
            </>
          )}
          {panel === 'remedy' && (
            <>
              <strong>你卡在哪一步？</strong>
              <div className="coach-actions">
                {suggestions.map(item => (
                  <button key={item} type="button" disabled={busy} onClick={() => setDifficulty(item)}>{item}</button>
                ))}
              </div>
              <textarea rows={2} maxLength={300} aria-label="遇到的困难" value={difficulty} disabled={busy}
                onChange={event => setDifficulty(event.target.value)} placeholder="可以写下困惑的地方，也可以留空，从最基本的一步开始。" />
              <details>
                <summary>结合我的课堂笔记（可选）</summary>
                <TextEditor label="笔记片段" placeholder="粘贴相关课件文字或导入笔记…" value={notes} setValue={setNotes} {...editorProps} />
              </details>
              <ImageAttachment image={noteImage} setImage={setNoteImage} {...editorProps} />
              <button className="coach-primary" type="button" disabled={busy || reading} onClick={() => request('remedy')}>
                {notes.trim() || noteImage ? '提交资料并补课' : '补一段基础'}
              </button>
              {remedies.map((item, i) => (
                <details key={i}><summary>最近补课 · {item.difficulty}</summary><Lesson content={item} /></details>
              ))}
            </>
          )}
          {panel === 'review' && (
            <>
              <strong>本次任务</strong>
              <p>{deliverable}</p>
              <ol>{criteria.map((criterion, index) => <li key={index}>{criterion}</li>)}</ol>
              <TextEditor label="我的成果" placeholder="写下解题过程、代码、设计说明或仿真结果…" value={submission}
                setValue={setSubmission} {...editorProps} />
              <ImageAttachment image={workImage} setImage={setWorkImage} {...editorProps} />
              <small>请写明思路或结果。AI 无法验证实物或实际运行情况。</small>
              <button className="coach-primary" type="button" disabled={!submission.trim() || busy || reading} onClick={() => request('review')}>
                <CheckCircle2 size={15} aria-hidden="true" />{review ? '修改后重新提交' : '提交评阅'}
              </button>
              {review && !busy && <Review review={review} onHelp={(criterion, feedback) => {
                setDifficulty((criterion + '。' + feedback).slice(0, 300))
                open('remedy')
              }} />}
            </>
          )}
          {reading && <p role="status">正在读取文件…</p>}
          {busy && <p role="status">{panel === 'review' ? '正在逐项评阅…' : '正在整理讲解与练习…'}</p>}
          {error && <p role="alert">{error}</p>}
          {error && panel === 'lesson' && <button type="button" onClick={() => request('lesson')}>重新生成</button>}
        </div>
      )}
    </section>
  )
}
