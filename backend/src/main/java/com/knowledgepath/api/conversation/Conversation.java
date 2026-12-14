package com.knowledgepath.api.conversation;

import com.knowledgepath.api.user.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "conversations")
public class Conversation {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  @Column(length = 120)
  private String topic;

  @Column(length = 160)
  private String title;

  private Long learningPathId;

  // Retain the old non-null columns for upgrades. Responses read live path data only.
  @Column(nullable = false, updatable = false)
  private int completedNodes;

  @Column(nullable = false, updatable = false)
  private int coins = 50;

  @OneToMany(mappedBy = "conversation", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("messageOrder asc")
  private List<ConversationMessage> messages = new ArrayList<>();

  @Column(nullable = false)
  private LocalDateTime createdAt;

  @Column(nullable = false)
  private LocalDateTime updatedAt;

  protected Conversation() {
  }

  public Conversation(User user, String topic, String title, Long learningPathId) {
    this.user = user;
    update(topic, title, learningPathId);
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

  User getUser() {
    return user;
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

  public Long getLearningPathId() {
    return learningPathId;
  }

  public List<ConversationMessage> getMessages() {
    return messages;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void update(String topic, String title, Long learningPathId) {
    this.topic = clean(topic, 120);
    this.title = clean(title, 160);
    this.learningPathId = learningPathId;
  }

  public ConversationMessage addMessage(String text, boolean userMessage) {
    ConversationMessage message = new ConversationMessage(this, messages.size() + 1, text, userMessage);
    messages.add(message);
    return message;
  }

  private String clean(String value, int maxLength) {
    if (value == null || value.isBlank()) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
  }
}
