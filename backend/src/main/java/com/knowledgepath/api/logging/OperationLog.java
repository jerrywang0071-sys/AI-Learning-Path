package com.knowledgepath.api.logging;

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
@Table(name = "operation_logs")
public class OperationLog {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  private User user;

  @Column(nullable = false, length = 80)
  private String action;

  @Column(length = 80)
  private String targetType;

  @Column(length = 80)
  private String targetId;

  @Column(columnDefinition = "TEXT")
  private String metadataJson;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected OperationLog() {
  }

  public OperationLog(User user, String action, String targetType, String targetId, String metadataJson) {
    this.user = user;
    this.action = action;
    this.targetType = targetType;
    this.targetId = targetId;
    this.metadataJson = metadataJson;
  }

  @PrePersist
  void prePersist() {
    createdAt = LocalDateTime.now();
  }
}
