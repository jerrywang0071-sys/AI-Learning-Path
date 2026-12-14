package com.knowledgepath.api.resource;

import com.knowledgepath.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;

@Entity
@Table(name = "personal_resources", uniqueConstraints = @UniqueConstraint(
    name = "uk_personal_resource_url", columnNames = {"user_id", "url_hash"}))
public class PersonalResource {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(name = "url_hash", length = 64, nullable = false)
  private String urlHash;

  @Column(name = "resource_json", columnDefinition = "TEXT", nullable = false)
  private String resourceJson;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected PersonalResource() {}

  PersonalResource(User user, String urlHash, String resourceJson) {
    this.user = user;
    this.urlHash = urlHash;
    this.resourceJson = resourceJson;
    this.createdAt = LocalDateTime.now();
  }

  static String hashUrl(String url) {
    try {
      byte[] canonical = ResourceUrlNormalizer.normalize(url).getBytes(StandardCharsets.UTF_8);
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical));
    } catch (NoSuchAlgorithmException unavailable) {
      throw new IllegalStateException(unavailable);
    }
  }

  String resourceJson() {
    return resourceJson;
  }
}
