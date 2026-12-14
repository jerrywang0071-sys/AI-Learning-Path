package com.knowledgepath.api.resource;

import com.knowledgepath.api.quality.MathCourseScope;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ResourceProviderPipeline {
  private static final Logger log = LoggerFactory.getLogger(ResourceProviderPipeline.class);
  private final List<ResourceProvider> providers;
  private final TranscriptVerificationService transcriptVerification;

  public ResourceProviderPipeline(
      List<ResourceProvider> providers,
      TranscriptVerificationService transcriptVerification) {
    this.providers = providers.stream()
        .sorted(Comparator.comparingInt(ResourceProvider::priority).thenComparing(ResourceProvider::id))
        .toList();
    this.transcriptVerification = transcriptVerification;
  }

  public List<ResourceCandidate> search(String topic, int limit, ResourceProvider.Scope scope) {
    return search(topic, limit, scope, Set.of());
  }

  public List<ResourceCandidate> search(
      String topic,
      int limit,
      ResourceProvider.Scope scope,
      Set<String> excludedProviderIds) {
    return collect(topic, limit, scope, excludedProviderIds, false);
  }

  /** Anonymous searches never run an online provider or transcript verification. */
  public List<ResourceCandidate> searchLocal(String topic, int limit, ResourceProvider.Scope scope) {
    return collect(topic, limit, scope, Set.of(), true);
  }

  private List<ResourceCandidate> collect(String topic, int limit, ResourceProvider.Scope scope,
      Set<String> excludedProviderIds, boolean localOnly) {
    ResourceProvider.ResourceQuery query = new ResourceProvider.ResourceQuery(topic, limit, scope);
    MathCourseScope mathCourse = MathCourseScope.explicitIn(query.topic());
    // Providers may cap their own results, so allow some headroom for rejected candidates.
    ResourceProvider.ResourceQuery providerQuery = mathCourse == null ? query
        : new ResourceProvider.ResourceQuery(query.topic(), query.limit() + Math.min(query.limit(), 5), query.scope());
    Set<String> urls = new LinkedHashSet<>();
    Set<String> semanticKeys = new LinkedHashSet<>();
    List<ResourceCandidate> results = new ArrayList<>();
    for (ResourceProvider provider : providers) {
      if (localOnly && !(provider instanceof LocalVerifiedResourceProvider)
          && !(provider instanceof CuratedReferenceProvider)) continue;
      if (!provider.isEnabled() || excludedProviderIds.contains(provider.id())) {
        continue;
      }
      try {
        for (ResourceCandidate candidate : provider.search(providerQuery)) {
          if (!inScope(query, candidate)) {
            continue;
          }
          // Explicit course conflicts must not use up the search limit before other providers run.
          if (mathCourse != null && mathCourse.conflictsWith(candidate.title(), candidate.description())) {
            continue;
          }
          String canonicalUrl = ResourceUrlNormalizer.normalize(candidate.url());
          String semanticKey = normalize(candidate.title()) + "|" + normalize(candidate.type())
              + "|" + hostOf(candidate.url());
          if (!urls.add(canonicalUrl) || !semanticKeys.add(semanticKey)) {
            continue;
          }
          results.add(candidate);
          if (results.size() >= query.limit()) {
            return localOnly ? results : enriched(results);
          }
        }
      } catch (RuntimeException exception) {
        log.warn("Resource provider '{}' failed safely", provider.id());
      }
    }
    return localOnly ? results : enriched(results);
  }

  List<ResourceCandidate> enriched(List<ResourceCandidate> results) {
    return transcriptVerification == null ? results : transcriptVerification.verifyTranscripts(results);
  }

  List<String> enabledProviderIds() {
    return providers.stream().filter(ResourceProvider::isEnabled).map(ResourceProvider::id).toList();
  }

  int priorityOf(String providerId) {
    return providers.stream()
        .filter(provider -> provider.id().equals(providerId))
        .mapToInt(ResourceProvider::priority)
        .findFirst()
        .orElse(Integer.MAX_VALUE);
  }

  private boolean inScope(ResourceProvider.ResourceQuery query, ResourceCandidate candidate) {
    if (candidate == null || candidate.title() == null || candidate.title().isBlank()
        || candidate.url() == null || candidate.url().isBlank()) {
      return false;
    }
    boolean video = "video".equalsIgnoreCase(candidate.type());
    if ((query.scope() == ResourceProvider.Scope.TEXT && video)
        || (query.scope() == ResourceProvider.Scope.VIDEO && !video)) {
      return false;
    }
    return true;
  }

  private String hostOf(String value) {
    try {
      URI uri = URI.create(value == null ? "" : value.trim());
      return uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
    } catch (Exception exception) {
      return "";
    }
  }

  private String normalize(String value) {
    return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("\\s+", "").trim();
  }
}
