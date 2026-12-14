package com.knowledgepath.api.resource;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class LocalVerifiedResourceProvider implements ResourceProvider {
  private final LearningResourceRepository repository;
  private final ResourceVerificationService verificationService;

  public LocalVerifiedResourceProvider(
      LearningResourceRepository repository,
      ResourceVerificationService verificationService) {
    this.repository = repository;
    this.verificationService = verificationService;
  }

  @Override
  public String id() {
    return "local-verified";
  }

  @Override
  public int priority() {
    return 20;
  }

  @Override
  public boolean isEnabled() {
    return true;
  }

  @Override
  public List<ResourceCandidate> search(ResourceQuery query) {
    List<LearningResource> resources = resourcesFor(query.topic());
    return resources.stream()
        .filter(resource -> verificationService.isCachedResourceEligible(resource, query.topic()))
        .filter(resource -> query.scope() != Scope.TEXT || !"video".equalsIgnoreCase(resource.getType()))
        .filter(resource -> query.scope() != Scope.VIDEO || "video".equalsIgnoreCase(resource.getType()))
        .sorted(Comparator
            .comparingInt(this::sourceRank)
            .thenComparing(Comparator.comparingInt(LearningResource::getQualityScore).reversed()))
        .limit(query.limit())
        .map(resource -> ResourceCandidate.fromPersisted(resource, id(), sourceType(resource)))
        .toList();
  }

  private List<LearningResource> resourcesFor(String topic) {
    if (topic.isBlank()) {
      return repository.findAll();
    }
    List<LearningResource> resources = new ArrayList<>();
    Set<Long> seenIds = new LinkedHashSet<>();
    List<String> queries = new ArrayList<>();
    queries.add(topic);
    if (ResourceSearchTerms.flyBuck(topic)) {
      queries.addAll(List.of("Fly-Buck", "Flybuck", "isolated buck", "隔离式降压", "隔离降压"));
    }
    for (String token : topic.split("[^\\p{L}\\p{N}+#.]+")) {
      if (token.length() >= 2 && !"node".equalsIgnoreCase(token)) {
        queries.add(token);
      }
    }
    for (String query : queries) {
      for (LearningResource resource : repository.search(query)) {
        if (resource.getId() == null || seenIds.add(resource.getId())) {
          resources.add(resource);
        }
      }
    }
    return resources;
  }

  private int sourceRank(LearningResource resource) {
    String sourceType = sourceType(resource);
    return switch (sourceType) {
      case "wikipedia" -> 0;
      case "official-text" -> 1;
      default -> 2;
    };
  }

  private String sourceType(LearningResource resource) {
    String url = resource.getUrl() == null ? "" : resource.getUrl().toLowerCase();
    if (url.contains("wikipedia.org/")) {
      return "wikipedia";
    }
    if (!"video".equalsIgnoreCase(resource.getType()) && verificationService.isOfficialTextHost(url)) {
      return "official-text";
    }
    return "local-verified";
  }
}
