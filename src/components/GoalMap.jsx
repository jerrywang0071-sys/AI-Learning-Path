import { CheckCircle2, Circle, Lock, GitBranch } from 'lucide-react'
import { LEVEL_NAMES } from '../utils/learningPlan'

const labels = { known: '初步掌握', review: '待巩固', unknown: '待补习', untested: '未诊断' }

export default function GoalMap({ path, onRevise }) {
  const { nodes, goal } = path
  const done = nodes.filter(node => node.status === 'completed')
  const finished = done.length === nodes.length
  return (
    <section className="goal-map" aria-label="目标与知识依赖">
      <div className="goal-map-heading">
        <strong><GitBranch size={16} /> {finished ? '项目已完成' : '任务路线'} · {done.length}/{nodes.length}</strong>
        <button type="button" onClick={onRevise}>调整目标</button>
      </div>
      <p><b>L{goal.level} {LEVEL_NAMES[goal.level]}</b>　{goal.objective}</p>
      <p>{goal.route}</p>
      <details>
        <summary>学习起点与能力记录</summary>
        <ul>
          {goal.background && <li>自评 · {goal.background}</li>}
          {!!goal.completedSkills?.length && <li>沿用经验 · {goal.completedSkills.join('、')}</li>}
          {goal.diagnosis?.map((entry, i) => <li key={i}>{labels[entry.state]} · {entry.skill}</li>)}
          {!goal.diagnosis?.length && <li>未进行起点诊断</li>}
          {done.map(node => <li key={node.order}>已验收 · L{node.task.level} {node.title}</li>)}
        </ul>
      </details>
      <ol aria-label="任务依赖图">
        {nodes.map(node => {
          const required = node.task.dependsOn
          const Icon = node.status === 'completed' ? CheckCircle2 : node.status === 'locked' ? Lock : Circle
          const state = node.status === 'completed' ? '已完成' : node.status === 'locked' ? '待解锁' : '可开始'
          return <li key={node.order}>
            <button type="button" className={node.status}
              disabled={node.status === 'locked'}
              onClick={() => document.querySelector(`[data-node-id="${node.id}"]`)?.scrollIntoView({ block: 'start' })}>
              <Icon size={15} aria-label={state} />
              <span>#{node.order}　{node.title}</span>
              <small>{required.length ? '依赖 ' + required.map(o => '#' + o).join('、') : '起点'} · {state}</small>
            </button>
          </li>
        })}
      </ol>
      <small>可并行完成已解锁的任务。调整目标会新建对话，保留这条路径和已完成记录。</small>
    </section>
  )
}
