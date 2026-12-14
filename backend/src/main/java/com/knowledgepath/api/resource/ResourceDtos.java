package com.knowledgepath.api.resource;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public final class ResourceDtos {
  private ResourceDtos() {
  }

  public record ResourceRequest(
      @NotBlank String type,
      @NotBlank String title,
      String description,
      @NotBlank String url,
      String platform,
      String tags) {
  }

  public record FeedbackRequest(@NotBlank String action) {
  }

  public record RefreshRequest(@NotBlank @jakarta.validation.constraints.Size(max = 300) String topic) {
  }

  public record RefreshResponse(String topic, String status) {
  }

  public record ResourceResponse(
      Long id,
      String type,
      String title,
      String description,
      String url,
      String platform,
      String tags,
      int qualityScore,
      int recommendationScore,
      String recommendationReason,
      long clickCount,
      long favoriteCount,
      long completeCount,
      boolean verified,
      boolean directVideo,
      String verificationNote,
      Integer viewCount,
      Integer durationSeconds,
      int mbtiMatchScore,
      SourceMetadata source) {
    public ResourceResponse(
        Long id,
        String type,
        String title,
        String description,
        String url,
        String platform,
        String tags,
        int qualityScore,
        int recommendationScore,
        String recommendationReason,
        long clickCount,
        long favoriteCount,
        long completeCount,
        boolean verified,
        boolean directVideo,
        String verificationNote,
        Integer viewCount,
        Integer durationSeconds,
        int mbtiMatchScore) {
      this(id, type, title, description, url, platform, tags, qualityScore, recommendationScore, recommendationReason,
          clickCount, favoriteCount, completeCount, verified, directVideo, verificationNote, viewCount, durationSeconds,
          mbtiMatchScore, SourceMetadata.legacy(verificationNote, "video".equalsIgnoreCase(type)));
    }

    public ResourceResponse(
        Long id,
        String type,
        String title,
        String description,
        String url,
        String platform,
        String tags,
        int qualityScore,
        int recommendationScore,
        String recommendationReason,
        long clickCount,
        long favoriteCount,
        long completeCount,
        boolean verified,
        boolean directVideo,
        String verificationNote,
        Integer viewCount,
        Integer durationSeconds) {
      this(id, type, title, description, url, platform, tags, qualityScore, recommendationScore, recommendationReason,
          clickCount, favoriteCount, completeCount, verified, directVideo, verificationNote, viewCount, durationSeconds, 0,
          SourceMetadata.legacy(verificationNote, "video".equalsIgnoreCase(type)));
    }

    public ResourceResponse(Long id, String type, String title, String description, String url, String platform, String tags, int qualityScore) {
      this(id, type, title, description, url, platform, tags, qualityScore, qualityScore * 20,
          "Quality-based fallback recommendation.", 0, 0, 0, false, false, null, null, null, 0,
          SourceMetadata.legacy(null, "video".equalsIgnoreCase(type)));
    }

    public static ResourceResponse from(LearningResource resource) {
      return new ResourceResponse(
          resource.getId(),
          resource.getType(),
          resource.getTitle(),
          resource.getDescription(),
          resource.getUrl(),
          resource.getPlatform(),
          resource.getTags(),
          resource.getQualityScore());
    }
  }

  public record SourceMetadata(
      String provider,
      String sourceType,
      String evidence,
      boolean contentTrusted,
      boolean transcriptVerified,
      String summaryStatus) {
    static SourceMetadata legacy(String evidence, boolean video) {
      return new SourceMetadata(
          "local-verified", "legacy", evidence, true, false,
          video ? ResourceCandidate.SUMMARY_NO_TRANSCRIPT : ResourceCandidate.SUMMARY_NOT_APPLICABLE);
    }
  }

  public record SearchItem(
      @com.fasterxml.jackson.annotation.JsonUnwrapped ResourceResponse resource,
      String ticket) {
    @com.fasterxml.jackson.annotation.JsonProperty("resourceKey")
    public String resourceKey() {
      return PersonalResource.hashUrl(resource.url());
    }
  }

  public record ResourceSearchResponse(@NotNull List<SearchItem> resources) {
  }
}
