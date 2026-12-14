import { apiRequest } from './apiClient.js';

const clampDays = (days) => Math.max(1, Math.min(30, Math.trunc(Number(days) || 7)));

const safeNumber = (value, fallback = 0) => {
  const number = Number(value);
  return Number.isFinite(number) ? number : fallback;
};

const safeWholeNumber = (value, fallback = 0) => Math.max(0, Math.trunc(safeNumber(value, fallback)));

export function normalizeDailySummary(summary = {}, requestedDays = 7) {
  const days = clampDays(summary.days ?? requestedDays);
  const records = Array.isArray(summary.records)
    ? summary.records.map(record => {
      const completedNodes = safeWholeNumber(record?.completedNodes);
      const pomodoroCount = safeWholeNumber(record?.pomodoroCount);
      const coinDelta = Math.trunc(safeNumber(record?.coinDelta));
      return {
        recordDate: record?.recordDate || '',
        completedNodes,
        pomodoroCount,
        coinDelta,
        active: Boolean(record?.active) || completedNodes > 0 || pomodoroCount > 0
      };
    })
    : [];
  const computedTotals = records.reduce((totals, record) => ({
    completedNodes: totals.completedNodes + record.completedNodes,
    pomodoroCount: totals.pomodoroCount + record.pomodoroCount,
    coinDelta: totals.coinDelta + record.coinDelta
  }), { completedNodes: 0, pomodoroCount: 0, coinDelta: 0 });
  return {
    days,
    totalCompletedNodes: safeWholeNumber(summary.totalCompletedNodes, computedTotals.completedNodes),
    totalPomodoroCount: safeWholeNumber(summary.totalPomodoroCount, computedTotals.pomodoroCount),
    totalCoinDelta: Math.trunc(safeNumber(summary.totalCoinDelta, computedTotals.coinDelta)),
    streakDays: Math.min(days, safeWholeNumber(summary.streakDays)),
    records
  };
}

export async function loadTodayRecord() {
  return apiRequest('/daily-records/today');
}

export async function loadRecordSummary(days = 7) {
  const safeDays = clampDays(days);
  const summary = await apiRequest(`/daily-records/summary?days=${safeDays}`);
  return normalizeDailySummary(summary, safeDays);
}

export async function updatePomodoro(action, revision, { studyMinutes, breakMinutes } = {}) {
  return apiRequest('/daily-records/pomodoro', {
    method: 'POST',
    body: JSON.stringify({ action, revision, studyMinutes, breakMinutes })
  });
}
