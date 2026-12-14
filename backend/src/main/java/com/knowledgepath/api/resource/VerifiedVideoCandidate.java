package com.knowledgepath.api.resource;

public record VerifiedVideoCandidate(
    String title,
    String description,
    String url,
    String platform,
    String tags,
    int qualityScore,
    int viewCount,
    int durationSeconds,
    String verificationNote) {
}
