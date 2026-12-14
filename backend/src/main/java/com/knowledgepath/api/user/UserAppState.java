package com.knowledgepath.api.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(
    name = "user_app_states",
    uniqueConstraints = @UniqueConstraint(name = "uk_user_app_states_user", columnNames = "user_id"))
public class UserAppState {
  public static final String DEFAULT_SELECTED_MODEL = "deepseek-v4-flash";
  public static final int DEFAULT_DAILY_GOAL = 3;
  public static final int DEFAULT_COINS = 50;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(nullable = false, length = 128)
  private String selectedModel = DEFAULT_SELECTED_MODEL;

  @Column(nullable = false, length = 512)
  private String customApiBaseUrl = "";

  @Column(nullable = false, length = 128)
  private String customApiModel = "";

  @Column(length = 8)
  private String mbtiType;

  @Column(nullable = false)
  private int dailyGoal = DEFAULT_DAILY_GOAL;

  // Legacy opening balance. New transactions are kept separately from preferences.
  @Column(nullable = false, updatable = false)
  private int coins = DEFAULT_COINS;

  private Long currentConversationId;

  private Long currentLearningPathId;

  @Lob
  @Column
  private String activeLearningPathJson;

  @Version
  @Column(nullable = false, columnDefinition = "bigint default 0")
  private long revision;

  @Column(nullable = false, columnDefinition = "bigint default 0")
  private long lastUpdateSequence;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  @Column(nullable = false)
  private LocalDateTime updatedAt;

  protected UserAppState() {
  }

  public UserAppState(User user) {
    this.user = user;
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

  public Long getId() {
    return id;
  }

  public String getSelectedModel() {
    return selectedModel;
  }

  public String getCustomApiBaseUrl() {
    return customApiBaseUrl;
  }

  public String getCustomApiModel() {
    return customApiModel;
  }

  public String getMbtiType() {
    return mbtiType;
  }

  public int getDailyGoal() {
    return dailyGoal;
  }

  public int getCoins() {
    return coins;
  }

  public Long getCurrentConversationId() {
    return currentConversationId;
  }

  public Long getCurrentLearningPathId() {
    return currentLearningPathId;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public long getRevision() {
    return revision;
  }

  public long getLastUpdateSequence() {
    return lastUpdateSequence;
  }

  public void update(
      String selectedModel,
      String customApiBaseUrl,
      String customApiModel,
      String mbtiType,
      int dailyGoal,
      long updateSequence) {
    this.selectedModel = blankToDefault(selectedModel, DEFAULT_SELECTED_MODEL);
    this.customApiBaseUrl = blankToDefault(customApiBaseUrl, "");
    this.customApiModel = blankToDefault(customApiModel, "");
    this.mbtiType = blankToNull(mbtiType);
    this.dailyGoal = Math.max(1, Math.min(10, dailyGoal));
    this.lastUpdateSequence = updateSequence;
  }

  /**
   * 指针修复后把序列归一为“修复前 + 1”（评审 W1-07）：repairInvalidPointers 可能连续清除
   * 对话与路径两个指针导致序列 +2，这里回写为单次递增；序列耗尽时拒绝。
   */
  public void normalizeSequenceAfterRepair(long sequenceBeforeRepair) {
    if (sequenceBeforeRepair == Long.MAX_VALUE) {
      throw new IllegalStateException("App state update sequence exhausted");
    }
    this.lastUpdateSequence = sequenceBeforeRepair + 1;
  }

  public void updateNavigation(Long currentConversationId, Long currentLearningPathId, long updateSequence) {
    this.currentConversationId = currentConversationId;
    if (!Objects.equals(this.currentLearningPathId, currentLearningPathId)) {
      this.activeLearningPathJson = null;
    }
    this.currentLearningPathId = currentLearningPathId;
    this.lastUpdateSequence = updateSequence;
  }

  public boolean clearConversationIfCurrent(Long conversationId) {
    if (conversationId == null || !conversationId.equals(currentConversationId)) {
      return false;
    }
    currentConversationId = null;
    currentLearningPathId = null;
    activeLearningPathJson = null;
    lastUpdateSequence++;
    return true;
  }

  public boolean clearLearningPathIfCurrent(Long learningPathId) {
    if (learningPathId == null || !learningPathId.equals(currentLearningPathId)) {
      return false;
    }
    currentLearningPathId = null;
    activeLearningPathJson = null;
    lastUpdateSequence++;
    return true;
  }

  private String blankToDefault(String value, String fallback) {
    return value == null || value.isBlank() ? fallback : value.trim();
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
