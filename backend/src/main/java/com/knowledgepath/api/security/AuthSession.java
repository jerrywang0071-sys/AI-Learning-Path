package com.knowledgepath.api.security;

import com.knowledgepath.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "auth_sessions", indexes = @Index(name = "idx_session_user_expiry", columnList = "user_id,expires_at"))
public class AuthSession {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(length = 36)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(name = "refresh_id", nullable = false, length = 36)
  private String refreshId;

  @Column(name = "expires_at", nullable = false)
  private long expiresAt;

  protected AuthSession() {
  }

  AuthSession(User user, long expiresAt) {
    this.user = user;
    this.expiresAt = expiresAt;
    rotate();
  }

  void rotate() {
    refreshId = UUID.randomUUID().toString();
  }

  String id() {
    return id;
  }

  User user() {
    return user;
  }

  String refreshId() {
    return refreshId;
  }

  long expiresAt() {
    return expiresAt;
  }
}
