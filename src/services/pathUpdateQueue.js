import { LearningPathConflictError, updateLearningPathWithRevision } from './learningService.js';

export { LearningPathConflictError };

/**
 * 学习路径更新队列：串行发送 PUT，携带 expectedRevision 与单调递增的 updateSequence，
 * 冲突（409）时重新加载最新路径并回调 onConflict；迟到旧响应（返回序列落后于已发序列）
 * 直接忽略，不覆盖本地较新的状态。
 */
export function createPathUpdateQueue({ learningPathId, loadPath, onConflict }) {
  if (!learningPathId) {
    throw new Error('path update queue requires a learning path id');
  }
  let revision = null;
  let clientSequence = 0;
  let generation = 0;
  let minimumRevision = 0;
  let inflight = Promise.resolve();

  const applyServerPath = (path) => {
    if (!path) return path;
    if (Number.isFinite(Number(path.revision))) {
      revision = Number(path.revision);
    }
    if (Number.isFinite(Number(path.updateSequence))) {
      clientSequence = Math.max(clientSequence, Number(path.updateSequence));
    }
    return path;
  };

  /**
   * @param {{ path: object, requireCommit?: boolean }} payload 下一次写入的完整路径快照
   */
  const push = (payload) => {
    if (payload.path?.id != null && String(payload.path.id) !== String(learningPathId)) {
      return Promise.reject(new Error('当前路径已切换，请重新加载后再保存'));
    }
    if (Number(payload.path?.revision) < minimumRevision) {
      return Promise.reject(new LearningPathConflictError());
    }
    // 刷新或切回已有路径时，第一笔写入也要接续服务端的修订号和序列。
    if (clientSequence === 0) applyServerPath(payload.path);
    const sequence = ++clientSequence;
    const queuedGeneration = generation;
    const run = async () => {
      if (queuedGeneration !== generation) return null;
      try {
        const saved = await updateLearningPathWithRevision(learningPathId, {
          path: payload.path,
          expectedRevision: revision,
          updateSequence: sequence
        });
        if (queuedGeneration !== generation || Number(saved?.updateSequence) < sequence) return null;
        // 已有更新的本地快照在排队时，只接续版本号，不把旧内容写回界面。
        applyServerPath(saved);
        return sequence === clientSequence ? saved : null;
      } catch (error) {
        if (queuedGeneration !== generation) return null;
        if (error?.status === 409 || error instanceof LearningPathConflictError) {
          // 冲突前排队的快照都基于旧内容，不得拿新 revision 覆盖其他窗口的更新。
          let fresh;
          try {
            fresh = await loadPath();
            if (queuedGeneration !== generation) return null;
          } finally {
            if (queuedGeneration === generation) generation += 1;
          }
          applyServerPath(fresh);
          minimumRevision = revision ?? 0;
          onConflict?.(fresh);
          if (payload.requireCommit) throw new LearningPathConflictError();
          return fresh;
        }
        throw error;
      }
    };
    const result = inflight.then(run, run);
    inflight = result.then(() => {}, () => {});
    return result;
  };

  const reset = () => {
    revision = null;
    clientSequence = 0;
    generation += 1;
    minimumRevision = 0;
  };

  return {
    push,
    reset,
    getRevision: () => revision,
    getSequence: () => clientSequence
  };
}
