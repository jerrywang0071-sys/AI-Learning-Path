package com.knowledgepath.api.resource;

public record ResourceCandidate(
    Long resourceId,
    String type,
    String title,
    String description,
    String url,
    String platform,
    String tags,
    int qualityScore,
    String provider,
    String sourceType,
    String evidence,
    boolean contentTrusted,
    boolean transcriptVerified,
    String summaryStatus,
    Integer viewCount,
    Integer durationSeconds,
    LearningResource persistedResource) {

  public static final String SUMMARY_NOT_APPLICABLE = "NOT_APPLICABLE";
  public static final String SUMMARY_AVAILABLE = "AVAILABLE_FROM_TRANSCRIPT";
  public static final String SUMMARY_NO_TRANSCRIPT = "UNAVAILABLE_NO_TRANSCRIPT";

  VerifiedVideoCandidate asVideo() {
    return new VerifiedVideoCandidate(title, description, url, platform, tags, qualityScore,
        viewCount == null ? 0 : viewCount, durationSeconds == null ? 0 : durationSeconds, evidence);
  }

  public static ResourceCandidate fromPersisted(LearningResource resource, String provider, String sourceType) {
    boolean video = "video".equalsIgnoreCase(resource.getType());
    return new ResourceCandidate(
        resource.getId(), resource.getType(), resource.getTitle(), resource.getDescription(), resource.getUrl(),
        resource.getPlatform(), resource.getTags(), resource.getQualityScore(), provider, sourceType,
        resource.getVerificationNote(), true, false,
        video ? SUMMARY_NO_TRANSCRIPT : SUMMARY_NOT_APPLICABLE,
        resource.getViewCount(), resource.getDurationSeconds(), resource);
  }

  public static ResourceCandidate fromVideo(VerifiedVideoCandidate candidate, String provider) {
    return new ResourceCandidate(
        null, "video", candidate.title(), candidate.description(), candidate.url(), candidate.platform(),
        candidate.tags(), candidate.qualityScore(), provider, "verified-video-search", candidate.verificationNote(),
        false, false, SUMMARY_NO_TRANSCRIPT, candidate.viewCount(), candidate.durationSeconds(), null);
  }
}
