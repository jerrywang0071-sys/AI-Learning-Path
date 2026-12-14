package com.knowledgepath.api.resource;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.quality.MathCourseScope;
import com.knowledgepath.api.user.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Comparator;
import java.util.List;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Set;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResourceService {
  private final LearningResourceRepository resourceRepository;
  private final ResourceFeedbackRepository feedbackRepository;
  private final EntityManager entityManager;
  private final ResourceRefreshDispatcher refreshDispatcher;
  private final ResourceVerificationService verificationService;
  private final ResourceProviderPipeline providerPipeline;

  public ResourceService(
      LearningResourceRepository resourceRepository,
      ResourceFeedbackRepository feedbackRepository,
      EntityManager entityManager,
      ResourceRefreshDispatcher refreshDispatcher,
      ResourceVerificationService verificationService,
      ResourceProviderPipeline providerPipeline) {
    this.resourceRepository = resourceRepository;
    this.feedbackRepository = feedbackRepository;
    this.entityManager = entityManager;
    this.refreshDispatcher = refreshDispatcher;
    this.verificationService = verificationService;
    this.providerPipeline = providerPipeline;
  }

  @Transactional(readOnly = true)
  public List<ResourceDtos.ResourceResponse> searchLocal(
      String query, String mbti, int limit, ResourceProvider.Scope scope) {
    return recommendations(providerPipeline.searchLocal(query, limit, scope), query, mbti, limit);
  }

  @PreAuthorize("isAuthenticated()")
  @Transactional(readOnly = true)
  public List<ResourceDtos.ResourceResponse> search(String query, String mbti) {
    return recommendations(providerPipeline.search(query, 20, ResourceProvider.Scope.ALL), query, mbti, 20);
  }

  private List<ResourceDtos.ResourceResponse> recommendations(
      List<ResourceCandidate> candidates, String topic, String mbti, int limit) {
    MathCourseScope course = MathCourseScope.explicitIn(topic);
    return candidates.stream()
        .map(candidate -> checkedCandidate(candidate, topic))
        .filter(Objects::nonNull)
        .filter(candidate -> course == null || !course.conflictsWith(candidate.title(), candidate.description()))
        .map(candidate -> toRecommendation(candidate, topic, mbti))
        .sorted(Comparator
            .comparingInt((ResourceDtos.ResourceResponse response) ->
                providerPipeline.priorityOf(response.source().provider()))
            .thenComparing(recommendationComparator(mbti)))
        .limit(limit)
        .toList();
  }

  @Transactional
  @PreAuthorize("hasRole('ADMIN')")
  public ResourceDtos.ResourceResponse importResource(ResourceDtos.ResourceRequest request) {
    ResourceVerificationService.Verification verification = verificationService.verifyImported(request);
    String normalizedUrl = request.url() == null ? "" : request.url().trim();
    if (!normalizedUrl.isBlank()) {
      java.util.Optional<LearningResource> existing = resourceRepository.findFirstByUrl(normalizedUrl);
      if (existing.isPresent()) {
        LearningResource resource = existing.get();
        if (!resource.getType().equalsIgnoreCase(request.type())) {
          throw new BadRequestException("资源类型与已收录记录不符");
        }
        resource.updateImportedMetadata(request.title(), request.description(), request.platform(), request.tags());
        LearningResource saved = resourceRepository.save(resource);
        return toRecommendation(saved, request.tags(), null);
      }
    }
    LearningResource resource = new LearningResource(
        request.type(),
        request.title(),
        request.description(),
        request.url(),
        request.platform(),
        request.tags());
    resource.markVerifiedResource(verification.note());
    enrichImportedResource(resource);
    LearningResource saved = resourceRepository.save(resource);
    return toRecommendation(saved, request.tags(), null);
  }

  @PreAuthorize("isAuthenticated()")
  @Transactional(readOnly = true)
  public List<ResourceDtos.ResourceResponse> searchVerifiedVideos(String query, String mbti, int limit) {
    return searchVideos(query, mbti, limit, false);
  }

  // Background AI jobs run without a request security context. This is a read-only operation.
  @Transactional(readOnly = true)
  public List<ResourceDtos.ResourceResponse> searchVerifiedVideosForRecommendation(String query, String mbti, int limit) {
    return searchVideos(query, mbti, limit, true);
  }

  /** Text providers use their own structural checks. The gateway also evaluates node relevance. */
  @Transactional(readOnly = true)
  public List<ResourceDtos.ResourceResponse> searchTextForRecommendation(String query, String mbti, int limit) {
    String topic = normalizeTopic(query);
    return providerPipeline.search(topic, limit, ResourceProvider.Scope.TEXT).stream()
        .filter(candidate -> "article".equals(candidate.type()) || "course".equals(candidate.type()))
        .map(candidate -> toRecommendation(candidate, topic, mbti))
        .toList();
  }

  private List<ResourceDtos.ResourceResponse> searchVideos(
      String query, String mbti, int limit, boolean realtimeFirst) {
    String topic = normalizeTopic(query);
    int safeLimit = Math.max(1, Math.min(limit, 10));
    List<ResourceDtos.ResourceResponse> matches = recommendations(providerPipeline.search(
        topic, safeLimit, ResourceProvider.Scope.VIDEO, realtimeFirst ? Set.of("local-verified") : Set.of()),
        topic, mbti, safeLimit);
    if (!realtimeFirst || matches.size() >= safeLimit) return matches;

    // Fill unused AI slots with local videos. Do not sort them ahead of fresh matches.
    List<ResourceDtos.ResourceResponse> combined = new ArrayList<>(matches);
    Set<String> seen = new java.util.HashSet<>();
    matches.forEach(match -> seen.add(ResourceUrlNormalizer.normalize(match.url())));
    List<ResourceCandidate> fallback = providerPipeline.searchLocal(topic, safeLimit, ResourceProvider.Scope.VIDEO)
        .stream()
        .filter(candidate -> seen.add(ResourceUrlNormalizer.normalize(candidate.url())))
        .limit(safeLimit - matches.size())
        .toList();
    if (!fallback.isEmpty()) {
      combined.addAll(recommendations(providerPipeline.enriched(fallback), topic, mbti, safeLimit - matches.size()));
    }
    return List.copyOf(combined);
  }

  @PreAuthorize("hasRole('ADMIN')")
  public ResourceDtos.RefreshResponse refreshAsync(User admin, String topic) {
    String safeTopic = topic.trim();
    refreshDispatcher.dispatch(admin.getId(), safeTopic);
    return new ResourceDtos.RefreshResponse(safeTopic, "PENDING");
  }

  @Transactional
  public long feedback(User user, Long resourceId, String action) {
    if (!Set.of("click", "favorite", "complete").contains(action)) {
      throw new BadRequestException("不支持的资源反馈类型");
    }
    // Serialize the first vote on this resource across all server instances.
    LearningResource resource = entityManager.find(LearningResource.class, resourceId, LockModeType.PESSIMISTIC_WRITE);
    if (resource == null) throw new NotFoundException("Resource not found");
    if (!feedbackRepository.existsByResource_IdAndUser_IdAndActionIgnoreCase(resourceId, user.getId(), action)) {
      feedbackRepository.save(new ResourceFeedback(user, resource, action));
    }
    return feedbackRepository.countUsers(resourceId, action);
  }

  private ResourceDtos.ResourceResponse toRecommendation(LearningResource resource, String query, String mbti) {
    long clickCount = feedbackRepository.countUsers(resource.getId(), "click");
    long favoriteCount = feedbackRepository.countUsers(resource.getId(), "favorite");
    long completeCount = feedbackRepository.countUsers(resource.getId(), "complete");
    int relevanceScore = relevanceScore(resource, query);
    int mbtiBonus = mbtiMatchScore(resource, mbti);
    int feedbackScore = (int) Math.min(30, clickCount * 2 + favoriteCount * 8 + completeCount * 12);
    int recommendationScore = Math.min(100, resource.getQualityScore() * 12 + relevanceScore + mbtiBonus + feedbackScore);
    return new ResourceDtos.ResourceResponse(
        resource.getId(),
        resource.getType(),
        resource.getTitle(),
        resource.getDescription(),
        resource.getUrl(),
        resource.getPlatform(),
        resource.getTags(),
        resource.getQualityScore(),
        recommendationScore,
        recommendationReason(resource, query, mbti, relevanceScore, mbtiBonus, clickCount, favoriteCount, completeCount),
        clickCount,
        favoriteCount,
        completeCount,
        resource.isVerified(),
        resource.isDirectVideo(),
        resource.getVerificationNote(),
        resource.getViewCount(),
        resource.getDurationSeconds(),
        mbtiBonus);
  }

  private ResourceDtos.ResourceResponse toRecommendation(ResourceCandidate candidate, String query, String mbti) {
    LearningResource resource = candidate.persistedResource();
    ResourceDtos.ResourceResponse base;
    if (resource != null) {
      base = toRecommendation(resource, query, mbti);
    } else {
      LearningResource transientResource = new LearningResource(
          candidate.type(), candidate.title(), candidate.description(), candidate.url(), candidate.platform(), candidate.tags());
      transientResource.setQualityScore(candidate.qualityScore());
      int relevance = relevanceScore(transientResource, query);
      int mbtiBonus = mbtiMatchScore(transientResource, mbti);
      int score = Math.min(100, candidate.qualityScore() * 12 + relevance + mbtiBonus);
      base = new ResourceDtos.ResourceResponse(
          candidate.resourceId(), candidate.type(), candidate.title(), candidate.description(), candidate.url(),
          candidate.platform(), candidate.tags(), candidate.qualityScore(), score,
          candidate.evidence(), 0, 0, 0, "video".equalsIgnoreCase(candidate.type()) || candidate.contentTrusted(),
          "video".equalsIgnoreCase(candidate.type()), candidate.evidence(), candidate.viewCount(),
          candidate.durationSeconds(), mbtiBonus);
    }
    return new ResourceDtos.ResourceResponse(
        base.id(), base.type(), base.title(), base.description(), base.url(), base.platform(), base.tags(),
        base.qualityScore(), base.recommendationScore(), base.recommendationReason(), base.clickCount(),
        base.favoriteCount(), base.completeCount(), base.verified(), base.directVideo(), base.verificationNote(),
        base.viewCount(), base.durationSeconds(), base.mbtiMatchScore(),
        new ResourceDtos.SourceMetadata(
            candidate.provider(), candidate.sourceType(), candidate.evidence(), candidate.contentTrusted(),
            candidate.transcriptVerified(), candidate.summaryStatus()));
  }

  // Read-only: a verified search result is not an approval to publish it.
  private ResourceCandidate checkedCandidate(ResourceCandidate candidate, String topic) {
    if (!"video".equalsIgnoreCase(candidate.type()) || candidate.persistedResource() != null) return candidate;
    try {
      verificationService.verifyVideoCandidate(topic, candidate.asVideo());
      return candidate;
    } catch (BadRequestException rejected) {
      return null;
    }
  }

  private Comparator<ResourceDtos.ResourceResponse> recommendationComparator(String mbti) {
    Comparator<ResourceDtos.ResourceResponse> comparator = Comparator
        .comparingInt(ResourceDtos.ResourceResponse::recommendationScore)
        .thenComparingInt(ResourceDtos.ResourceResponse::qualityScore)
        .thenComparing(response -> response.title() == null ? "" : response.title());
    if (mbti != null && mbti.length() >= 4) {
      comparator = Comparator
          .comparingInt(ResourceDtos.ResourceResponse::mbtiMatchScore)
          .thenComparing(comparator);
    }
    return comparator.reversed();
  }

  private int relevanceScore(LearningResource resource, String query) {
    if (query == null || query.isBlank()) {
      return 8;
    }
    String normalizedQuery = query.toLowerCase();
    int score = 0;
    if (contains(resource.getTitle(), normalizedQuery)) {
      score += 24;
    }
    if (contains(resource.getTags(), normalizedQuery)) {
      score += 16;
    }
    if (contains(resource.getDescription(), normalizedQuery)) {
      score += 10;
    }
    if (contains(resource.getPlatform(), normalizedQuery)) {
      score += 6;
    }
    return Math.min(32, score);
  }

  private boolean contains(String value, String normalizedQuery) {
    return value != null && value.toLowerCase().contains(normalizedQuery);
  }

  private int mbtiMatchScore(LearningResource resource, String mbti) {
    if (mbti == null || mbti.length() < 4) {
      return 0;
    }
    String type = resource.getType() == null ? "" : resource.getType().toLowerCase();
    String text = ((resource.getTitle() == null ? "" : resource.getTitle()) + " "
        + (resource.getDescription() == null ? "" : resource.getDescription()) + " "
        + (resource.getTags() == null ? "" : resource.getTags())).toLowerCase();
    int bonus = 0;
    if (mbti.charAt(0) == 'E' && "video".equals(type)) bonus += 7;
    if (mbti.charAt(0) == 'I' && "article".equals(type)) bonus += 7;
    if (mbti.charAt(1) == 'S' && (text.contains("practice") || text.contains("project") || text.contains("实战"))) bonus += 6;
    if (mbti.charAt(1) == 'N' && (text.contains("official") || text.contains("documentation") || text.contains("原理"))) bonus += 6;
    if (mbti.charAt(2) == 'T' && (text.contains("documentation") || text.contains("reference") || text.contains("官方"))) bonus += 5;
    if (mbti.charAt(2) == 'F' && ("video".equals(type) || text.contains("course"))) bonus += 5;
    if (mbti.charAt(3) == 'J' && "course".equals(type)) bonus += 7;
    if (mbti.charAt(3) == 'P' && "video".equals(type)) bonus += 5;
    return Math.min(20, bonus);
  }

  private String recommendationReason(
      LearningResource resource,
      String query,
      String mbti,
      int relevanceScore,
      int mbtiBonus,
      long clickCount,
      long favoriteCount,
      long completeCount) {
    List<String> reasons = new ArrayList<>();
    if (query != null && !query.isBlank() && relevanceScore > 0) {
      reasons.add("matches the search topic");
    }
    if ("video".equalsIgnoreCase(resource.getType()) && resource.isDirectVideo() && resource.isVerified()) {
      reasons.add("verified direct video page");
    }
    if (resource.getQualityScore() >= 4) {
      reasons.add("high-quality curated resource");
    } else {
      reasons.add("baseline curated resource");
    }
    if (mbtiBonus > 0 && mbti != null && !mbti.isBlank()) {
      reasons.add("fits " + mbti.toUpperCase() + " learning preference");
    }
    if (favoriteCount > 0 || completeCount > 0) {
      reasons.add("validated by " + favoriteCount + " favorites and " + completeCount + " completions");
    } else if (clickCount > 0) {
      reasons.add("has recent learner clicks");
    }
    return String.join("; ", reasons);
  }

  private void enrichImportedResource(LearningResource resource) {
    if ("video".equalsIgnoreCase(resource.getType()) && isDirectVideoUrl(resource.getUrl())) {
      resource.markDirectVideoCandidate("Direct video URL format accepted; not externally verified.");
    }
  }

  private boolean isDirectVideoUrl(String url) {
    if (url == null) {
      return false;
    }
    return url.matches("(?i)^https://www\\.bilibili\\.com/video/BV[0-9A-Za-z]+.*")
        || url.matches("(?i)^https://(www\\.)?youtube\\.com/watch\\?v=[0-9A-Za-z_-]+.*")
        || url.matches("(?i)^https://youtu\\.be/[0-9A-Za-z_-]+.*");
  }

  private String normalizeTopic(String topic) {
    if (topic == null || topic.isBlank()) {
      return "general learning";
    }
    return topic.trim();
  }
}
