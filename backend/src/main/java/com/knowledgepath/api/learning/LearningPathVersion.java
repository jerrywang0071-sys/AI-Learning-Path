package com.knowledgepath.api.learning;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "learning_path_versions")
public class LearningPathVersion {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private LearningPath path;

  @Column(nullable = false, length = 40)
  private String reason;

  @Lob
  @Column(nullable = false)
  private String snapshotJson;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected LearningPathVersion() {
  }

  public LearningPathVersion(LearningPath path, String reason, String snapshotJson) {
    this.path = path;
    this.reason = reason;
    this.snapshotJson = snapshotJson;
  }

  @PrePersist
  void prePersist() {
    createdAt = LocalDateTime.now();
  }
}
