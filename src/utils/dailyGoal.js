export const getDailyGoalProgress = (completed, goal) => {
  const numericGoal = Number(goal)
  const numericCompleted = Number(completed)
  const safeGoal = Number.isFinite(numericGoal) ? Math.max(1, Math.floor(numericGoal)) : 1
  const actualCompleted = Number.isFinite(numericCompleted) ? Math.max(0, Math.floor(numericCompleted)) : 0
  const displayedCompleted = actualCompleted

  return {
    actualCompleted,
    displayedCompleted,
    goal: safeGoal,
    percent: Math.min(100, Math.round((actualCompleted / safeGoal) * 100))
  }
}
