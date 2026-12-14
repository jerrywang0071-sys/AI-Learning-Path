package com.knowledgepath.api.resource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.config.AppProperties;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class GoogleCustomSearchResourceProvider implements ResourceProvider {
  private static final Set<String> API_HOSTS = Set.of("customsearch.googleapis.com");
  private final AppProperties properties;
  private final SecureResourceHttpClient httpClient;
  private final ObjectMapper objectMapper;
  private final ResourceVerificationService verificationService;
  private final UntrustedContentGuard contentGuard;

  public GoogleCustomSearchResourceProvider(
      AppProperties properties,
      SecureResourceHttpClient httpClient,
      ObjectMapper objectMapper,
      ResourceVerificationService verificationService,
      UntrustedContentGuard contentGuard) {
    this.properties = properties;
    this.httpClient = httpClient;
    this.objectMapper = objectMapper;
    this.verificationService = verificationService;
    this.contentGuard = contentGuard;
  }

  @Override
  public String id() {
    return "google-custom-search";
  }

  @Override
  public int priority() {
    return 30;
  }

  @Override
  public boolean isEnabled() {
    return properties.getResources().isGoogleEnabled()
        && !properties.getResources().getGoogleApiKey().isBlank()
        && !properties.getResources().getGoogleCx().isBlank();
  }

  @Override
  public List<ResourceCandidate> search(ResourceQuery query) {
    if (!isEnabled() || query.scope() == Scope.VIDEO || query.topic().isBlank()) {
      return List.of();
    }
    try {
      String endpoint = "https://customsearch.googleapis.com/customsearch/v1?key="
          + URLEncoder.encode(properties.getResources().getGoogleApiKey(), StandardCharsets.UTF_8)
          + "&cx=" + URLEncoder.encode(properties.getResources().getGoogleCx(), StandardCharsets.UTF_8)
          + "&num=" + Math.min(10, query.limit())
          + "&q=" + URLEncoder.encode(query.topic(), StandardCharsets.UTF_8);
      JsonNode items = objectMapper.readTree(httpClient.get(URI.create(endpoint), API_HOSTS, id())).path("items");
      if (!items.isArray()) {
        return List.of();
      }
      List<ResourceCandidate> candidates = new ArrayList<>();
      for (JsonNode item : items) {
        String url = item.path("link").asText("");
        String title = contentGuard.sanitize(item.path("title").asText("")).text();
        UntrustedContentGuard.SanitizedText snippet = contentGuard.sanitize(item.path("snippet").asText(""));
        if (title.isBlank() || !verificationService.isSafeProviderCandidate(url, title, snippet.text(), query.topic())) {
          continue;
        }
        candidates.add(new ResourceCandidate(
            null, "article", title, snippet.text(), url, "Google Custom Search", null, 4, id(),
            verificationService.isOfficialTextHost(url) ? "official-text" : "allowlisted-text",
            "Google Custom Search official API"
                + (snippet.injectionDetected() ? "; prompt-injection-isolated=true" : ""),
            false, false, ResourceCandidate.SUMMARY_NOT_APPLICABLE, null, null, null));
      }
      return candidates;
    } catch (Exception exception) {
      if (exception instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      return List.of();
    }
  }
}
