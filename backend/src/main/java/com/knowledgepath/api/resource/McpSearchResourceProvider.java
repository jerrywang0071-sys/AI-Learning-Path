package com.knowledgepath.api.resource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.config.AppProperties;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class McpSearchResourceProvider implements ResourceProvider {
  static final String TOOL_NAME = "search_resources";
  private final AppProperties properties;
  private final SecureResourceHttpClient httpClient;
  private final ObjectMapper objectMapper;
  private final ResourceVerificationService verificationService;
  private final UntrustedContentGuard contentGuard;

  public McpSearchResourceProvider(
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
    return "mcp-streamable-http";
  }

  @Override
  public int priority() {
    return 40;
  }

  @Override
  public boolean isEnabled() {
    if (!properties.getResources().isMcpEnabled()
        || properties.getResources().getMcpEndpoint().isBlank()
        || properties.getResources().mcpAllowedHostSet().isEmpty()) {
      return false;
    }
    try {
      SecureResourceHttpClient.validateUri(
          URI.create(properties.getResources().getMcpEndpoint()),
          properties.getResources().mcpAllowedHostSet());
      return true;
    } catch (Exception exception) {
      return false;
    }
  }

  @Override
  public List<ResourceCandidate> search(ResourceQuery query) {
    if (!isEnabled() || query.scope() == Scope.VIDEO || query.topic().isBlank()) {
      return List.of();
    }
    try {
      Map<String, Object> payload = Map.of(
          "jsonrpc", "2.0",
          "id", "knowledge-path-resource-search",
          "method", "tools/call",
          "params", Map.of(
              "name", TOOL_NAME,
              "arguments", Map.of("query", query.topic(), "limit", query.limit())));
      String raw = httpClient.postJson(
          URI.create(properties.getResources().getMcpEndpoint()),
          objectMapper.writeValueAsString(payload),
          properties.getResources().mcpAllowedHostSet(),
          id());
      JsonNode resources = objectMapper.readTree(jsonRpcPayload(raw))
          .path("result").path("structuredContent").path("resources");
      if (!resources.isArray()) {
        return List.of();
      }
      List<ResourceCandidate> candidates = new ArrayList<>();
      for (JsonNode item : resources) {
        if (!hasOnlyExpectedShape(item)) {
          continue;
        }
        String url = item.path("url").asText("");
        String title = contentGuard.sanitize(item.path("title").asText("")).text();
        UntrustedContentGuard.SanitizedText description = contentGuard.sanitize(item.path("description").asText(""));
        UntrustedContentGuard.SanitizedText evidence = contentGuard.sanitize(item.path("evidence").asText(""));
        if (title.isBlank() || !verificationService.isSafeProviderCandidate(url, title, description.text(), query.topic())) {
          continue;
        }
        candidates.add(new ResourceCandidate(
            null, "article", title, description.text(), url, "MCP", null, 4, id(), "allowlisted-mcp",
            "MCP tool=" + TOOL_NAME + (evidence.text().isBlank() ? "" : "; evidence=" + evidence.text())
                + (description.injectionDetected() || evidence.injectionDetected()
                    ? "; prompt-injection-isolated=true" : ""),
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

  private boolean hasOnlyExpectedShape(JsonNode item) {
    if (!item.isObject() || !item.path("title").isTextual() || !item.path("url").isTextual()) {
      return false;
    }
    Set<String> allowedFields = Set.of("title", "url", "description", "source", "evidence");
    List<String> fields = new ArrayList<>();
    item.fieldNames().forEachRemaining(fields::add);
    return fields.stream().allMatch(allowedFields::contains);
  }

  private String jsonRpcPayload(String raw) {
    String trimmed = raw == null ? "" : raw.trim();
    if (!trimmed.startsWith("data:")) {
      return trimmed;
    }
    StringBuilder data = new StringBuilder();
    for (String line : trimmed.split("\\R")) {
      if (line.startsWith("data:")) {
        String value = line.substring(5).trim();
        if (!value.isEmpty() && !"[DONE]".equals(value)) {
          if (data.length() > 0) {
            data.append('\n');
          }
          data.append(value);
        }
      }
    }
    String joined = data.toString().trim();
    if (joined.startsWith("{") && joined.endsWith("}")) {
      return joined;
    }
    return balancedJson(joined);
  }

  /**
   * Scans a multi-event SSE stream for the first balanced JSON object, skipping
   * event boundaries such as {@code [DONE]} and interstitial lines.
   */
  private String balancedJson(String text) {
    if (text == null || text.isEmpty()) {
      return "{}";
    }
    int start = text.indexOf('{');
    if (start < 0) {
      return "{}";
    }
    int depth = 0;
    boolean inString = false;
    boolean escaped = false;
    for (int index = start; index < text.length(); index++) {
      char character = text.charAt(index);
      if (inString) {
        if (escaped) {
          escaped = false;
        } else if (character == '\\') {
          escaped = true;
        } else if (character == '"') {
          inString = false;
        }
        continue;
      }
      if (character == '"') {
        inString = true;
      } else if (character == '{') {
        depth++;
      } else if (character == '}') {
        depth--;
        if (depth == 0) {
          return text.substring(start, index + 1);
        }
      }
    }
    return "{}";
  }
}
