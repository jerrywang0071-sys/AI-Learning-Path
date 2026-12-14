package com.knowledgepath.api.mbti;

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
@Table(name = "mbti_results")
public class MbtiResult {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  @Column(nullable = false, length = 4)
  private String type;

  @Column(nullable = false, length = 16)
  private String mode;

  @Column(columnDefinition = "TEXT")
  private String scoresJson;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected MbtiResult() {
  }

  public MbtiResult(User user, String type, String mode, String scoresJson) {
    this.user = user;
    this.type = type;
    this.mode = mode;
    this.scoresJson = scoresJson;
  }

  @PrePersist
  void prePersist() {
    createdAt = LocalDateTime.now();
  }

  public Long getId() {
    return id;
  }

  public String getType() {
    return type;
  }

  public String getMode() {
    return mode;
  }

  public String getScoresJson() {
    return scoresJson;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }
}
