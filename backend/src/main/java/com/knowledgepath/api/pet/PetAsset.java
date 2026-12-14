package com.knowledgepath.api.pet;

import com.knowledgepath.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "pet_assets")
public class PetAsset {
  @Id
  @Column(length = 36)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  @Column(nullable = false, length = 24)
  private String visualMode;

  @Column(nullable = false, length = 120)
  private String originalFilename;

  @Column(nullable = false, length = 80)
  private String contentType;

  @Column(nullable = false)
  private long sizeBytes;

  @Column(nullable = false, length = 1024)
  private String storagePath;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected PetAsset() {
  }

  public PetAsset(User user, String visualMode, String originalFilename, String contentType, long sizeBytes, String storagePath) {
    this.id = UUID.randomUUID().toString();
    this.user = user;
    this.visualMode = visualMode;
    this.originalFilename = originalFilename;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.storagePath = storagePath;
  }

  @PrePersist
  void prePersist() {
    createdAt = LocalDateTime.now();
  }

  public String getId() {
    return id;
  }

  public String getVisualMode() {
    return visualMode;
  }

  public String getOriginalFilename() {
    return originalFilename;
  }

  public String getContentType() {
    return contentType;
  }

  public long getSizeBytes() {
    return sizeBytes;
  }

  public String getStoragePath() {
    return storagePath;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }
}
