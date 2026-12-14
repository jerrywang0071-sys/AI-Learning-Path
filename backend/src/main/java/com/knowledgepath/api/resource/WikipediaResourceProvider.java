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
public class WikipediaResourceProvider implements ResourceProvider {
  private static final Set<String> HOSTS = Set.of("zh.wikipedia.org", "en.wikipedia.org");
  private final AppProperties properties;
  private final SecureResourceHttpClient httpClient;
  private final ObjectMapper objectMapper;
  private final UntrustedContentGuard contentGuard;
  private final ResourceVerificationService verificationService;

  public WikipediaResourceProvider(
      AppProperties properties,
      SecureResourceHttpClient httpClient,
      ObjectMapper objectMapper,
      UntrustedContentGuard contentGuard,
      ResourceVerificationService verificationService) {
    this.properties = properties;
    this.httpClient = httpClient;
    this.objectMapper = objectMapper;
    this.contentGuard = contentGuard;
    this.verificationService = verificationService;
  }

  @Override
  public String id() {
    return "wikipedia";
  }

  @Override
  public int priority() {
    return 10;
  }

  @Override
  public boolean isEnabled() {
    return properties.getResources().isWikipediaEnabled();
  }

  @Override
  public List<ResourceCandidate> search(ResourceQuery query) {
    if (!isEnabled() || query.scope() == Scope.VIDEO || query.topic().isBlank()) {
      return List.of();
    }
    try {
      String endpoint = "https://zh.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch="
          + URLEncoder.encode(query.topic(), StandardCharsets.UTF_8)
          + "&gsrlimit=" + query.limit()
          + "&prop=extracts%7Cinfo&exintro=1&explaintext=1&inprop=url&format=json&formatversion=2";
      JsonNode pages = objectMapper.readTree(httpClient.get(URI.create(endpoint), HOSTS, id()))
          .path("query").path("pages");
      if (!pages.isArray()) {
        return List.of();
      }
      List<ResourceCandidate> candidates = new ArrayList<>();
      for (JsonNode page : pages) {
        String title = page.path("title").asText("");
        String url = page.path("fullurl").asText("");
        UntrustedContentGuard.SanitizedText extract = contentGuard.sanitize(page.path("extract").asText(""));
        if (title.isBlank() || url.isBlank()
            || !verificationService.isSafeProviderCandidate(url, title, extract.text(), query.topic())) {
          continue;
        }
        String evidence = "Wikipedia API pageid=" + page.path("pageid").asText("unknown")
            + (extract.injectionDetected() ? "; prompt-injection-isolated=true" : "");
        candidates.add(new ResourceCandidate(
            null, "article", title, extract.text(), url, "Wikipedia", null, 5, id(), "wikipedia",
            evidence, false, false, ResourceCandidate.SUMMARY_NOT_APPLICABLE, null, null, null));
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
