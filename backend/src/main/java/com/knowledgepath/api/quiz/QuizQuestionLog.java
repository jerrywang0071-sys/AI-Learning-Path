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
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * 每道已出测验题的登记记录：稳定题目 ID、规范化指纹、知识点与答案。
 * 用于服务端去重，以及向生成提示词提供“已出题摘要”。
 */
@Entity
@Table(
    name = "quiz_question_log",
    uniqueConstraints = @UniqueConstraint(name = "uk_quiz_question_user_fingerprint", columnNames = {"user_id", "fingerprint"}))
public class QuizQuestionLog {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  /** 稳定题目 ID：取规范化指纹前 16 位。 */
  @Column(nullable = false, length = 64)
  private String questionId;

  /** 规范化指纹：题干与选项排序后的 SHA-256 十六进制，不依赖选项顺序。 */
  @Column(nullable = false, length = 64)
  private String fingerprint;

  @Column(length = 180)
  private String nodeTitle;

  @Column(length = 500)
  private String question;

  @Column(length = 120)
  private String knowledgePoint;

  private Integer answerIndex;

  /** 0 为首批，1 起为追加练习批次。 */
  private Integer round;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected QuizQuestionLog() {
  }

  public QuizQuestionLog(
      User user,
      String questionId,
      String fingerprint,
      String nodeTitle,
      String question,
      String knowledgePoint,
      Integer answerIndex,
      Integer round) {
    this.user = user;
    this.questionId = questionId;
    this.fingerprint = fingerprint;
    this.nodeTitle = nodeTitle;
    this.question = question;
    this.knowledgePoint = knowledgePoint;
    this.answerIndex = answerIndex;
    this.round = round;
  }

  @PrePersist
  void prePersist() {
    createdAt = LocalDateTime.now();
  }

  public Long getId() {
    return id;
  }

  public User getUser() {
    return user;
  }

  public String getQuestionId() {
    return questionId;
  }

  public String getFingerprint() {
    return fingerprint;
  }

  public String getNodeTitle() {
    return nodeTitle;
  }

  public String getQuestion() {
    return question;
  }

  public String getKnowledgePoint() {
    return knowledgePoint;
  }

  public Integer getAnswerIndex() {
    return answerIndex;
  }

  public Integer getRound() {
    return round;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }
}
