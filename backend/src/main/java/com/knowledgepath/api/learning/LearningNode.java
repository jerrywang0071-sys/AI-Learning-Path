package com.knowledgepath.api.learning;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "learning_nodes")
public class LearningNode {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private LearningPath path;

  @Column(nullable = false)
  private int nodeOrder;

  @Column(nullable = false, length = 180)
  private String title;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(columnDefinition = "TEXT")
  private String resourcesJson;

  @Column(columnDefinition = "TEXT")
  private String viewedResourcesJson;

  @Lob
  private String taskJson;

  // 讲解、补课与评审累积后可能超过 MySQL TEXT 的字节上限。
  @Lob
  private String studyJson;

  @Column(columnDefinition = "TEXT")
  private String resourceWarning;

  @Column(nullable = false, length = 24)
  private String status = "locked";

  protected LearningNode() {
  }

  public LearningNode(int nodeOrder, String title, String description, String resourcesJson, String viewedResourcesJson, String status) {
    update(nodeOrder, title, description, resourcesJson, viewedResourcesJson, status);
  }

  void attach(LearningPath path) {
    this.path = path;
  }

  public Long getId() {
    return id;
  }

  public int getNodeOrder() {
    return nodeOrder;
  }

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public String getResourcesJson() {
    return resourcesJson;
  }

  public String getViewedResourcesJson() {
    return viewedResourcesJson;
  }

  public String getStatus() {
    return status;
  }

  void setReady(boolean ready) {
    this.status = ready ? "unlocked" : "locked";
  }

  public String getTaskJson() {
    return taskJson;
  }

  public String getStudyJson() {
    return studyJson;
  }

  public String getResourceWarning() {
    return resourceWarning;
  }

  void updateGuidance(String taskJson, String studyJson, String resourceWarning) {
    // 旧版客户端仅回传资源、进度时，保留已保存的任务与辅导。
    if (taskJson != null) this.taskJson = taskJson;
    if (studyJson != null) this.studyJson = studyJson;
    if (resourceWarning != null) {
      this.resourceWarning = resourceWarning.isBlank() ? null : resourceWarning;
    }
  }

  public void update(int nodeOrder, String title, String description, String resourcesJson, String viewedResourcesJson, String status) {
    this.nodeOrder = nodeOrder;
    this.title = title;
    this.description = description;
    this.resourcesJson = resourcesJson;
    this.viewedResourcesJson = viewedResourcesJson;
    this.status = status == null ? "locked" : status;
  }
}
