package com.knowledgepath.api.quality;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

@Service
public class TopicProfileService {
  private static final Logger log = LoggerFactory.getLogger(TopicProfileService.class);

  private final ObjectMapper objectMapper;
  private volatile List<TopicProfile> profiles;

  public TopicProfileService(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public Optional<TopicProfile> resolve(String topic) {
    String normalizedTopic = normalize(topic);
    if (normalizedTopic.isBlank()) {
      return Optional.empty();
    }
    return profiles().stream()
        .filter(profile -> profile.topicAliases.stream()
            .map(this::normalize)
            .anyMatch(alias -> !alias.isBlank() && (normalizedTopic.contains(alias) || alias.contains(normalizedTopic))))
        .findFirst();
  }

  public List<TopicProfile> profiles() {
    List<TopicProfile> current = profiles;
    if (current != null) {
      return current;
    }
    synchronized (this) {
      if (profiles == null) {
        profiles = loadProfiles();
      }
      return profiles;
    }
  }

  public String normalize(String value) {
    return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
  }

  private List<TopicProfile> loadProfiles() {
    ClassPathResource resource = new ClassPathResource("topic-profiles.json");
    if (!resource.exists()) {
      return List.of();
    }
    try (InputStream input = resource.getInputStream()) {
      TopicProfilesFile file = objectMapper.readValue(input, TopicProfilesFile.class);
      return file.profiles == null ? List.of() : file.profiles;
    } catch (Exception exception) {
      log.warn("Unable to load topic profile configuration; falling back to generic quality rules.", exception);
      return List.of();
    }
  }

  public static class TopicProfilesFile {
    public List<TopicProfile> profiles = new ArrayList<>();
  }

  public static class TopicProfile {
    public String id = "";
    public List<String> topicAliases = new ArrayList<>();
    public List<String> keywords = new ArrayList<>();
    public List<String> foundations = new ArrayList<>();
    public List<String> advanced = new ArrayList<>();
    public List<String> genericTerms = new ArrayList<>();
    public List<CoverageGroup> coverageGroups = new ArrayList<>();
    public List<ConflictGroup> conflictGroups = new ArrayList<>();
    public ResourceMatch resourceMatch = new ResourceMatch();
  }

  public static class CoverageGroup {
    public String name = "";
    public List<String> requiredTerms = new ArrayList<>();
    public List<String> optionalTerms = new ArrayList<>();
    public String matchScope = "nodeOnly";
  }

  public static class ConflictGroup {
    public String name = "";
    public List<String> terms = new ArrayList<>();
    public List<String> conflicts = new ArrayList<>();
  }

  public static class ResourceMatch {
    public int minCoreTokenHits = 2;
    public boolean allowTopicFallbackWhenNodeWeak = true;
    public List<String> excludedResourceTitleTerms = new ArrayList<>();
  }
}
