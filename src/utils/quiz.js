// 测验纯逻辑工具：通关判定、计分、本地指纹去重与排除项收集。
// 本地指纹用于会话内“展示层”去重兜底；后端另有权威指纹（SHA-256）与已出题注册表。

export const INITIAL_BATCH_SIZE = 3
export const INITIAL_PASS_CORRECT = 2

export function normalizeQuizText(value) {
  return String(value == null ? '' : value)
    .toLowerCase()
    .replace(/[\s\u3000.,，。!！?？;；:：'"“”‘’()（）[\]【】{}《》<>、/\\|-]+/g, '')
}

// 会话级确定性指纹（djb2 十六进制）：题干 + 排序后的选项，选项顺序不影响指纹。
export function localQuestionFingerprint(question) {
  const q = question || {}
  const options = Array.isArray(q.options)
    ? [...q.options].map((option) => normalizeQuizText(option)).sort()
    : []
  return djb2Hex(`${normalizeQuizText(q.question)}|${options.join('|')}`)
}

function djb2Hex(value) {
  let hash = 5381
  for (let i = 0; i < value.length; i += 1) {
    hash = ((hash << 5) + hash + value.charCodeAt(i)) >>> 0
  }
  return hash.toString(16).padStart(8, '0')
}

// 首批 3 题以 2/3 通关；其余批次同样按 2/3 的阈值统计正确率。
export function quizPassThreshold(total) {
  return Math.max(INITIAL_PASS_CORRECT, Math.ceil((Number(total) || 0) * 0.6))
}

export function isInitialBatchPass(correct, total) {
  return correct >= quizPassThreshold(total)
}

// 只按“每道题的实际答案数组”计分，杜绝最后一题被重复计分。
export function computeScore(answers, questions) {
  if (!Array.isArray(answers) || !Array.isArray(questions)) {
    return 0
  }
  let correct = 0
  answers.forEach((selected, index) => {
    const question = questions[index]
    if (question && selected === question.answer) {
      correct += 1
    }
  })
  return correct
}

function seenKeysForQuestion(question) {
  const q = question || {}
  const fingerprint = localQuestionFingerprint(q)
  const id = q.questionId || q.id || ''
  const text = normalizeQuizText(q.question)
  return {
    fingerprintKey: `fp:${fingerprint}`,
    idKey: id ? `id:${id}` : '',
    textKey: text ? `q:${text}` : ''
  }
}

export function isQuestionSeen(question, seen) {
  const keys = seenKeysForQuestion(question)
  return seen.has(keys.fingerprintKey)
    || (keys.idKey && seen.has(keys.idKey))
    || (keys.textKey && seen.has(keys.textKey))
}

export function markQuestionSeen(question, seen) {
  const keys = seenKeysForQuestion(question)
  seen.set(keys.fingerprintKey, true)
  if (keys.idKey) {
    seen.set(keys.idKey, true)
  }
  if (keys.textKey) {
    seen.set(keys.textKey, true)
  }
}

// 用后端已出题摘要（含权威指纹与稳定 ID）初始化会话去重表。
export function seedSeenFromIssued(seen, issuedQuestions) {
  for (const item of issuedQuestions || []) {
    if (!item) {
      continue
    }
    if (item.fingerprint) {
      seen.set(`fp:${item.fingerprint}`, true)
    }
    if (item.questionId) {
      seen.set(`id:${item.questionId}`, true)
    }
    const text = normalizeQuizText(item.question)
    if (text) {
      seen.set(`q:${text}`, true)
    }
  }
}

// 过滤新批次中的重复题；未重复的题同时登记进 seen。
export function filterNewQuestions(questions, seen) {
  const fresh = []
  const duplicates = []
  for (const question of questions || []) {
    if (isQuestionSeen(question, seen)) {
      duplicates.push(question)
      continue
    }
    markQuestionSeen(question, seen)
    fresh.push(question)
  }
  return { fresh, duplicates }
}

// 从 seen 中收集稳定 ID 与指纹，随追加练习请求提交给后端做第二重去重。
export function collectExcludes(seen) {
  const questionIds = []
  const fingerprints = []
  for (const key of seen.keys()) {
    if (key.startsWith('fp:')) {
      fingerprints.push(key.slice(3))
    } else if (key.startsWith('id:')) {
      questionIds.push(key.slice(3))
    }
  }
  return {
    excludeQuestionIds: [...new Set(questionIds)],
    excludeFingerprints: [...new Set(fingerprints)]
  }
}
