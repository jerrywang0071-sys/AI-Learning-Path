package com.knowledgepath.api.ai;

import com.knowledgepath.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "ai_jobs")
public class AiJob {
  @Id
  @Column(length = 36)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  @Column(nullable = false, length = 40)
  private String type;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 24)
  private AiJobStatus status = AiJobStatus.PENDING;

  @Column(length = 40)
  private String provider;

  @Column(length = 120)
  private String model;

  @Column(columnDefinition = "TEXT")
  private String prompt;

  @Column(columnDefinition = "TEXT")
  private String inputJson;

  @Column(columnDefinition = "MEDIUMTEXT")
  private String resultJson;

  @Enumerated(EnumType.STRING)
  @Column(length = 32)
  private AiJobPhase phase;

  private Integer progress;

  @Column(length = 240)
  private String safeSummary;

  @Column(columnDefinition = "MEDIUMTEXT")
  private String partialResultJson;

  @Column(columnDefinition = "TEXT")
  private String clarificationJson;

  @Column(columnDefinition = "TEXT")
  private String scopeProfileJson;

  @Column(columnDefinition = "TEXT")
  private String errorMessage;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  @Column(nullable = false)
  private LocalDateTime updatedAt;

  protected AiJob() {
  }

  public AiJob(User user, String type, String provider, String model, String prompt, String inputJson) {
    this.id = UUID.randomUUID().toString();
    this.user = user;
    this.type = type;
    this.provider = provider;
    this.model = model;
    this.prompt = prompt;
    this.inputJson = inputJson;
  }

  @PrePersist
  void prePersist() {
    LocalDateTime now = LocalDateTime.now();
    createdAt = now;
    updatedAt = now;
  }

  @PreUpdate
  void preUpdate() {
    updatedAt = LocalDateTime.now();
  }

  public String getId() {
    return id;
  }

  public User getUser() {
    return user;
  }

  public String getType() {
    return type;
  }

  public AiJobStatus getStatus() {
    return status;
  }

  public String getProvider() {
    return provider;
  }

  public String getModel() {
    return model;
  }

  public String getPrompt() {
    return prompt;
  }

  public String getInputJson() {
    return inputJson;
  }

  public String getResultJson() {
    return resultJson;
  }

  public String getErrorMessage() {
    return errorMessage;
  }

  public AiJobPhase getPhase() {
    return phase;
  }

  public int getProgress() {
    return progress == null ? 0 : progress;
  }

  public String getSafeSummary() {
    return safeSummary;
  }

  public String getPartialResultJson() {
    return partialResultJson;
  }

  public String getClarificationJson() {
    return clarificationJson;
  }

  public String getScopeProfileJson() {
    return scopeProfileJson;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void initialize(AiJobPhase phase, int progress, String safeSummary, String scopeProfileJson) {
    requireStatus(AiJobStatus.PENDING);
    this.phase = phase;
    this.progress = boundedProgress(progress);
    this.safeSummary = safeSummary;
    this.scopeProfileJson = scopeProfileJson;
  }

  public void markNeedsInput(String clarificationJson, String safeSummary) {
    requireStatus(AiJobStatus.PENDING);
    this.status = AiJobStatus.NEEDS_INPUT;
    this.phase = AiJobPhase.SCOPE_DEFINITION;
    this.progress = Math.max(getProgress(), 5);
    this.clarificationJson = clarificationJson;
    this.safeSummary = safeSummary;
  }

  public void applyScopeResolution(String prompt, String inputJson, String scopeProfileJson) {
    requireStatus(AiJobStatus.RUNNING);
    this.prompt = prompt;
    this.inputJson = inputJson;
    this.scopeProfileJson = scopeProfileJson;
  }

  public void markNeedsInputFromRunning(String clarificationJson, String safeSummary) {
    requireStatus(AiJobStatus.RUNNING);
    this.status = AiJobStatus.NEEDS_INPUT;
    this.phase = AiJobPhase.SCOPE_DEFINITION;
    this.progress = Math.max(getProgress(), 15);
    this.clarificationJson = clarificationJson;
    this.safeSummary = safeSummary;
  }

  public void resumeAfterClarification(String prompt, String inputJson, String scopeProfileJson) {
    requireStatus(AiJobStatus.NEEDS_INPUT);
    this.status = AiJobStatus.PENDING;
    this.prompt = prompt;
    this.inputJson = inputJson;
    this.scopeProfileJson = scopeProfileJson;
    this.clarificationJson = null;
    this.phase = AiJobPhase.SCOPE_DEFINITION;
    this.progress = 10;
    this.safeSummary = "范围已锁定，等待生成路径骨架。";
    this.errorMessage = null;
  }

  public void markRunning(AiJobPhase phase, int progress, String safeSummary) {
    requireStatus(AiJobStatus.PENDING);
    status = AiJobStatus.RUNNING;
    updateProgress(phase, progress, safeSummary, null);
  }

  public void updateProgress(AiJobPhase phase, int progress, String safeSummary, String partialResultJson) {
    requireStatus(AiJobStatus.RUNNING);
    int nextProgress = boundedProgress(progress);
    if (nextProgress < getProgress()) {
      throw new IllegalStateException("AI job progress cannot move backwards");
    }
    this.phase = phase;
    this.progress = Math.min(nextProgress, 99);
    this.safeSummary = safeSummary;
    if (partialResultJson != null) {
      this.partialResultJson = partialResultJson;
    }
  }

  public void markSucceeded(String resultJson) {
    requireStatus(AiJobStatus.RUNNING);
    this.status = AiJobStatus.SUCCEEDED;
    this.resultJson = resultJson;
    this.partialResultJson = resultJson;
    this.phase = AiJobPhase.COMPLETED;
    this.progress = 100;
    this.safeSummary = "任务已完成。";
    this.clarificationJson = null;
    this.errorMessage = null;
  }

  public void markFailed(String errorMessage) {
    if (status != AiJobStatus.PENDING && status != AiJobStatus.RUNNING) {
      throw new IllegalStateException("AI job cannot fail from status " + status);
    }
    this.status = AiJobStatus.FAILED;
    this.errorMessage = errorMessage;
    this.safeSummary = "任务未能完成。";
  }

  /** 允许从等待澄清（NEEDS_INPUT）、排队（PENDING）或执行中（RUNNING）取消任务。 */
  public void markCancelled(String errorMessage) {
    if (status != AiJobStatus.PENDING && status != AiJobStatus.RUNNING && status != AiJobStatus.NEEDS_INPUT) {
      throw new IllegalStateException("AI job cannot be cancelled from status " + status);
    }
    this.status = AiJobStatus.FAILED;
    this.errorMessage = errorMessage;
    this.safeSummary = "任务已取消。";
  }

  private void requireStatus(AiJobStatus expected) {
    if (status != expected) {
      throw new IllegalStateException("AI job must be " + expected + " but was " + status);
    }
  }

  private int boundedProgress(int value) {
    if (value < 0 || value > 100) {
      throw new IllegalArgumentException("AI job progress must be between 0 and 100");
    }
    return value;
  }
}
