export const LEVEL_NAMES = ['', '认识', '理解', '分析', '应用', '设计', '创新']

// Course paths are sequential. Project tasks can be attempted in parallel when
// all their prerequisites have been demonstrated, regardless of database IDs.
export function unlockReadyNodes(nodes) {
  const done = new Set(nodes.filter(n => n.status === 'completed').map(n => n.order))
  return nodes.map((node, index) => {
    if (done.has(node.order)) return node
    const required = node.task?.dependsOn ?? (index ? [nodes[index - 1].order] : [])
    return { ...node, status: required.every(order => done.has(order)) ? 'unlocked' : 'locked' }
  })
}

export function goalForRevision(path) {
  const completed = path.nodes.filter(n => n.status === 'completed').map(n => n.title)
  return {
    ...path.goal,
    completedSkills: [...new Set([...completed, ...(path.goal?.completedSkills || [])])].slice(0, 24)
  }
}
