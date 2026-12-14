package com.knowledgepath.api.conversation;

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
@Table(name = "conversation_messages")
public class ConversationMessage {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private Conversation conversation;

  @Column(nullable = false)
  private int messageOrder;

  @Lob
  @Column(nullable = false)
  private String text;

  @Column(nullable = false)
  private boolean userMessage;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected ConversationMessage() {
  }

  public ConversationMessage(Conversation conversation, int messageOrder, String text, boolean userMessage) {
    this.conversation = conversation;
    this.messageOrder = messageOrder;
    this.text = text == null ? "" : text;
    this.userMessage = userMessage;
  }

  @PrePersist
  void prePersist() {
    createdAt = LocalDateTime.now();
  }

  public Long getId() {
    return id;
  }

  public int getMessageOrder() {
    return messageOrder;
  }

  public String getText() {
    return text;
  }

  public boolean isUserMessage() {
    return userMessage;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }
}
