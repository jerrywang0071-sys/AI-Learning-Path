package com.knowledgepath.api.resource;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class BilibiliResourceProvider implements ResourceProvider {
  private final BilibiliVideoSearchClient client;
  private final UntrustedContentGuard contentGuard;

  public BilibiliResourceProvider(BilibiliVideoSearchClient client, UntrustedContentGuard contentGuard) {
    this.client = client;
    this.contentGuard = contentGuard;
  }

  @Override public String id() { return "bilibili"; }
  @Override public int priority() { return 50; }
  @Override public boolean isEnabled() { return true; }

  @Override
  public List<ResourceCandidate> search(ResourceQuery query) {
    if (query.scope() == Scope.TEXT) {
      return List.of();
    }
    return client.search(query.topic(), query.limit()).stream()
        .map(candidate -> sanitized(candidate, id()))
        .toList();
  }

  private ResourceCandidate sanitized(VerifiedVideoCandidate candidate, String provider) {
    UntrustedContentGuard.SanitizedText title = contentGuard.sanitize(candidate.title());
    UntrustedContentGuard.SanitizedText description = contentGuard.sanitize(candidate.description());
    ResourceCandidate result = ResourceCandidate.fromVideo(new VerifiedVideoCandidate(
        title.text(), description.text(), candidate.url(), candidate.platform(), candidate.tags(), candidate.qualityScore(),
        candidate.viewCount(), candidate.durationSeconds(), candidate.verificationNote()), provider);
    if (!title.injectionDetected() && !description.injectionDetected()) {
      return result;
    }
    return new ResourceCandidate(
        result.resourceId(), result.type(), result.title(), result.description(), result.url(), result.platform(), result.tags(),
        result.qualityScore(), result.provider(), result.sourceType(), result.evidence() + "; prompt-injection-isolated=true",
        false, false, result.summaryStatus(), result.viewCount(), result.durationSeconds(), null);
  }
}
