package com.knowledgepath.api.learning;

import com.knowledgepath.api.user.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "learning_paths")
public class LearningPath {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  @Column(length = 36, unique = true)
  private String sourceJobId;

  void bindSource(String id) {
    this.sourceJobId = id;
  }

  @Column(nullable = false, length = 160)
  private String topic;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(length = 16)
  private String mbtiType;

  /**
   * AI 锁定的通用学习范围（domain/software/version/scope）。
   *
   * <p>作为 JSON 随路径持久化，避免刷新、外链返回或切换对话后丢失范围并退化为某个
   * 固定学科的默认逻辑。
   */
  @Column(columnDefinition = "TEXT")
  private String scopeProfileJson;

  @Lob
  private String goalJson;

  @Column(nullable = false)
  private int progress;

  @Version
  @Column(nullable = false, columnDefinition = "bigint default 0")
  private long revision;

  @Column(nullable = false, columnDefinition = "bigint default 0")
  private long lastUpdateSequence;

  @OneToMany(mappedBy = "path", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("nodeOrder asc")
  private List<LearningNode> nodes = new ArrayList<>();

  @Column(nullable = false)
  private LocalDateTime createdAt;

  @Column(nullable = false)
  private LocalDateTime updatedAt;

  protected LearningPath() {
  }

  public LearningPath(
      User user,
      String topic,
      String title,
      String description,
      String mbtiType,
      String scopeProfileJson) {
    this.user = user;
    this.topic = topic;
    this.title = title;
    this.description = description;
    this.mbtiType = mbtiType;
    this.scopeProfileJson = scopeProfileJson;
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

  public String getTopic() {
    return topic;
  }

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public String getMbtiType() {
    return mbtiType;
  }

  public String getScopeProfileJson() {
    return scopeProfileJson;
  }

  public String getGoalJson() {
    return goalJson;
  }

  void updateGoalJson(String goalJson) {
    if (goalJson != null) {
      this.goalJson = goalJson;
    }
  }

  public int getProgress() {
    return progress;
  }

  public long getRevision() {
    return revision;
  }

  public long getLastUpdateSequence() {
    return lastUpdateSequence;
  }

  public List<LearningNode> getNodes() {
    return nodes;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void addNode(LearningNode node) {
    node.attach(this);
    nodes.add(node);
  }

  public void replaceNodes(List<LearningNode> nextNodes) {
    nodes.clear();
    for (LearningNode node : nextNodes) {
      addNode(node);
    }
  }

  public void updateDetails(String title, String description) {
    if (title != null && !title.isBlank()) {
      String trimmed = title.trim();
      this.title = trimmed.length() <= 200 ? trimmed : trimmed.substring(0, 200);
    }
    if (description != null) {
      this.description = description;
    }
  }

  public void updateScopeProfileJson(String scopeProfileJson) {
    if (scopeProfileJson != null && !scopeProfileJson.isBlank()) {
      this.scopeProfileJson = scopeProfileJson;
    }
  }

  public void setProgress(int progress) {
    this.progress = Math.max(0, Math.min(100, progress));
  }

  public void acceptUpdateSequence(long updateSequence) {
    this.lastUpdateSequence = updateSequence;
  }
}
