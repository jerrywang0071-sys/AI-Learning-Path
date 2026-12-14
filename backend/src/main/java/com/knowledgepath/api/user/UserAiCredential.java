package com.knowledgepath.api.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

@Entity
@Table(name = "user_ai_credentials",
    uniqueConstraints = @UniqueConstraint(name = "uk_user_provider", columnNames = {"user_id", "provider"}))
public class UserAiCredential {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  @Column(nullable = false, length = 32)
  private String provider;

  @Column(nullable = false, length = 2048)
  private String encryptedApiKey;

  @Column(nullable = false, length = 32)
  private String keyPreview;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  @Column(nullable = false)
  private LocalDateTime updatedAt;

  protected UserAiCredential() {
  }

  public UserAiCredential(User user, String provider, String encryptedApiKey, String keyPreview) {
    this.user = user;
    this.provider = provider;
    this.encryptedApiKey = encryptedApiKey;
    this.keyPreview = keyPreview;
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

  public String getProvider() {
    return provider;
  }

  public String getEncryptedApiKey() {
    return encryptedApiKey;
  }

  public String getKeyPreview() {
    return keyPreview;
  }

  public void replaceSecret(String encryptedApiKey, String keyPreview) {
    this.encryptedApiKey = encryptedApiKey;
    this.keyPreview = keyPreview;
  }
}
