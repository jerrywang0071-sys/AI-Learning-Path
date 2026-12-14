package com.knowledgepath.api.ai;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

@Service
public class AiJobDispatcher {
  private final TaskExecutor aiTaskExecutor;

  public AiJobDispatcher(@Qualifier("aiTaskExecutor") TaskExecutor aiTaskExecutor) {
    this.aiTaskExecutor = aiTaskExecutor;
  }

  public void dispatch(String jobId, Runnable fallbackRunner) {
    aiTaskExecutor.execute(fallbackRunner);
  }
}
