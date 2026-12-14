package com.knowledgepath.api.resource;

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
@Table(name = "resource_feedback")
public class ResourceFeedback {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private LearningResource resource;

  @Column(nullable = false, length = 24)
  private String action;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected ResourceFeedback() {
  }

  public ResourceFeedback(User user, LearningResource resource, String action) {
    this.user = user;
    this.resource = resource;
    this.action = action;
  }

  @PrePersist
  void prePersist() {
    createdAt = LocalDateTime.now();
  }
}
