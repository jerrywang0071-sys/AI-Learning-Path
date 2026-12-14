package com.knowledgepath.api.quiz;

import com.knowledgepath.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "quiz_attempts")
public class QuizAttempt {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  // 历史记录没有出题凭据，保留展示，但永远不能作为通关依据。
  @Column(length = 36, unique = true)
  private String jobId;
  private Long pathId;
  private Long nodeId;
  private Boolean passed;

  @Column(length = 180)
  private String nodeTitle;

  @Column(nullable = false)
  private int score;

  @Column(nullable = false)
  private int total;

  @Column(columnDefinition = "TEXT")
  private String questionsJson;

  @Column(columnDefinition = "TEXT")
  private String answersJson;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected QuizAttempt() {
  }

  QuizAttempt(User user, String jobId, Long pathId, Long nodeId, String nodeTitle,
      int score, int total, boolean passed, String questionsJson, String answersJson) {
    this.user = user;
    this.jobId = jobId;
    this.pathId = pathId;
    this.nodeId = nodeId;
    this.passed = passed;
    this.nodeTitle = nodeTitle;
    this.score = score;
    this.total = total;
    this.questionsJson = questionsJson;
    this.answersJson = answersJson;
  }

  @PrePersist
  void prePersist() {
    createdAt = LocalDateTime.now();
  }

  public Long getId() {
    return id;
  }

  public String getJobId() {
    return jobId;
  }

  public boolean isPassed() {
    return Boolean.TRUE.equals(passed);
  }

  public String getNodeTitle() {
    return nodeTitle;
  }

  public int getScore() {
    return score;
  }

  public int getTotal() {
    return total;
  }

  public String getQuestionsJson() {
    return questionsJson;
  }

  public String getAnswersJson() {
    return answersJson;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }
}
