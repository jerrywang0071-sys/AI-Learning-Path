package com.knowledgepath.api.resource;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "resources")
public class LearningResource {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 24)
  private String type;

  @Column(nullable = false, length = 220)
  private String title;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(nullable = false, length = 1024)
  private String url;

  @Column(length = 80)
  private String platform;

  @Column(length = 160)
  private String tags;

  @Column(nullable = false)
  private int qualityScore = 3;

  @Column(nullable = false)
  private boolean verified = false;

  @Column(nullable = false)
  private boolean directVideo = false;

  @Column(length = 420)
  private String verificationNote;

  private Integer viewCount;

  private Integer durationSeconds;

  private LocalDateTime verifiedAt;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected LearningResource() {
  }

  public LearningResource(String type, String title, String description, String url, String platform, String tags) {
    this.type = type;
    this.title = title;
    this.description = description;
    this.url = url;
    this.platform = platform;
    this.tags = tags;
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

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public String getUrl() {
    return url;
  }

  public String getPlatform() {
    return platform;
  }

  public String getTags() {
    // Older video imports prefixed the provider tags with a learner's search query.
    if (tags != null && "video".equalsIgnoreCase(type)) {
      int marker = tags.toLowerCase(java.util.Locale.ROOT).lastIndexOf(",verified-video,");
      if (marker >= 0) return tags.substring(marker + 1);
    }
    return tags;
  }

  public int getQualityScore() {
    return qualityScore;
  }

  public boolean isVerified() {
    return verified;
  }

  public boolean isDirectVideo() {
    return directVideo;
  }

  public String getVerificationNote() {
    return verificationNote;
  }

  public Integer getViewCount() {
    return viewCount;
  }

  public Integer getDurationSeconds() {
    return durationSeconds;
  }

  public LocalDateTime getVerifiedAt() {
    return verifiedAt;
  }

  public void setQualityScore(int qualityScore) {
    this.qualityScore = Math.max(1, Math.min(5, qualityScore));
  }

  /** 导入去重时刷新已存在资源的展示元数据（空值保留原值）。 */
  public void updateImportedMetadata(String title, String description, String platform, String tags) {
    if (title != null && !title.isBlank()) {
      this.title = title.trim();
    }
    if (description != null && !description.isBlank()) {
      this.description = description.trim();
    }
    if (platform != null && !platform.isBlank()) {
      this.platform = platform.trim();
    }
    if (tags != null && !tags.isBlank()) {
      this.tags = tags.trim();
    }
  }

  public void markVerifiedVideo(String verificationNote, Integer viewCount, Integer durationSeconds) {
    this.verified = true;
    this.directVideo = true;
    this.verificationNote = verificationNote;
    this.viewCount = viewCount;
    this.durationSeconds = durationSeconds;
    this.verifiedAt = LocalDateTime.now();
  }

  public void markVerifiedResource(String verificationNote) {
    this.verified = true;
    this.verificationNote = verificationNote;
    this.verifiedAt = LocalDateTime.now();
  }

  public void markDirectVideoCandidate(String verificationNote) {
    this.directVideo = true;
    this.verificationNote = verificationNote;
  }
}
