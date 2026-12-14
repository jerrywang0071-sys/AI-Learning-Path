package com.knowledgepath.api.resource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.config.AppProperties;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
public class BilibiliVideoSearchClient {
  private static final String SEARCH_ENDPOINT = "https://api.bilibili.com/x/web-interface/wbi/search/type";
  private static final List<String> GENERIC_SEARCH_WORDS = List.of(
      "学习", "课程", "教程", "入门", "基础", "知识", "知识点", "内容", "方法", "阶段", "资源", "视频",
      "的", "之", "与", "和", "意义", "心灵", "准备", "启程", "旅程", "之旅", "星空", "直觉", "理性",
      "诗篇", "篇章", "之舞");
  private static final List<String> CORE_LEARNING_TERMS = List.of(
      "高等数学", "线性代数", "概率论", "微积分", "机器学习", "深度学习", "数据结构", "操作系统",
      "计算机网络", "导数", "极限", "积分", "函数", "矩阵", "向量", "概率", "统计", "算法");

  private final AppProperties properties;
  private final ObjectMapper objectMapper;
  private final SecureResourceHttpClient httpClient;

  public BilibiliVideoSearchClient(
      AppProperties properties,
      ObjectMapper objectMapper,
      SecureResourceHttpClient httpClient) {
    this.properties = properties;
    this.objectMapper = objectMapper;
    this.httpClient = httpClient;
  }

  public List<VerifiedVideoCandidate> search(String query, int limit) {
    if (!properties.getResources().isVideoSearchEnabled() || query == null || query.isBlank()) {
      return List.of();
    }
    int safeLimit = Math.max(1, Math.min(limit, properties.getResources().getVideoSearchLimit()));
    long timeoutNanos = Duration.ofSeconds(
        Math.max(2, properties.getResources().getVideoSearchTimeoutSeconds())).toNanos();
    long deadlineNanos = System.nanoTime() + timeoutNanos;
    Set<String> seenUrls = new LinkedHashSet<>();
    List<VerifiedVideoCandidate> combined = new ArrayList<>();
    try {
      for (String keyword : searchKeywords(query.trim())) {
        long remainingMillis = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime());
        if (remainingMillis <= 0) {
          break;
        }
        String url = SEARCH_ENDPOINT
            + "?search_type=video&page=1&order=totalrank&keyword="
            + URLEncoder.encode(keyword, StandardCharsets.UTF_8);
        String body = httpClient.get(
            URI.create(url),
            Set.of("api.bilibili.com"),
            "bilibili",
            java.util.Map.of("Referer", "https://www.bilibili.com", "Origin", "https://www.bilibili.com")).trim();
        if (!body.startsWith("{")) {
          continue;
        }
        for (VerifiedVideoCandidate candidate : parseResponse(body, query.trim(), safeLimit)) {
          if (seenUrls.add(candidate.url())) {
            combined.add(candidate);
          }
          if (combined.size() >= safeLimit) {
            return combined;
          }
        }
      }
      return combined;
    } catch (IOException | InterruptedException | RuntimeException ex) {
      if (ex instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      return combined;
    }
  }

  private List<VerifiedVideoCandidate> parseResponse(String body, String query, int limit) throws IOException {
    JsonNode root = objectMapper.readTree(body);
    if (root.path("code").asInt(-1) != 0) {
      return List.of();
    }
    JsonNode results = root.path("data").path("result");
    if (!results.isArray()) {
      return List.of();
    }
    Set<String> seen = new LinkedHashSet<>();
    List<VerifiedVideoCandidate> videos = new ArrayList<>();
    for (JsonNode item : results) {
      String bvid = item.path("bvid").asText("");
      if (bvid.isBlank() || !seen.add(bvid)) {
        continue;
      }
      String title = clean(item.path("title").asText(""));
      String description = clean(item.path("description").asText(""));
      String author = clean(item.path("author").asText(""));
      if (ResourceSearchTerms.flyBuck(query)
          ? !ResourceSearchTerms.flyBuck(title + " " + description)
          : !looksRelevant(query, title + " " + description + " " + author)) {
        continue;
      }
      int views = parseNumber(item.path("play").asText(""));
      int durationSeconds = parseDurationSeconds(item.path("duration").asText(""));
      String videoUrl = "https://www.bilibili.com/video/" + bvid;
      videos.add(new VerifiedVideoCandidate(
          title,
          buildDescription(description, author, views, durationSeconds),
          videoUrl,
          "Bilibili",
          "verified-video,bilibili," + bvid,
          qualityScore(views, durationSeconds),
          views,
          durationSeconds,
          "Verified from Bilibili WBI search with bvid " + bvid + "."));
      if (videos.size() >= limit) {
        break;
      }
    }
    return videos;
  }

  private String clean(String value) {
    String withoutTags = value == null ? "" : value.replaceAll("<[^>]*>", "");
    return HtmlUtils.htmlUnescape(withoutTags).replaceAll("\\s+", " ").trim();
  }

  private boolean looksRelevant(String query, String text) {
    String normalizedText = normalize(text);
    List<String> tokens = relevanceTokens(query);
    List<String> coreTokens = tokens.stream()
        .filter(this::isCoreLearningToken)
        .toList();
    if (!coreTokens.isEmpty()) {
      return coreTokens.stream().map(this::normalize).anyMatch(normalizedText::contains);
    }
    boolean hasUsefulToken = false;
    for (String token : tokens) {
      String normalizedToken = normalize(token);
      if (normalizedToken.length() < 2) {
        continue;
      }
      hasUsefulToken = true;
      if (normalizedText.contains(normalizedToken)) {
        return true;
      }
    }
    return !hasUsefulToken;
  }

  private List<String> searchKeywords(String query) {
    Set<String> keywords = new LinkedHashSet<>();
    addKeyword(keywords, query);
    addKeyword(keywords, String.join(" ", relevanceTokens(query).stream().limit(5).toList()));
    addKeyword(keywords, String.join(" ", relevanceTokens(query).stream().limit(2).toList()));
    relevanceTokens(query).stream().limit(3).forEach(token -> addKeyword(keywords, token));
    return ResourceSearchTerms.keywords(query, keywords, true);
  }

  private void addKeyword(Set<String> keywords, String keyword) {
    String normalized = keyword == null ? "" : keyword.replaceAll("\\s+", " ").trim();
    if (!normalized.isBlank()) {
      keywords.add(normalized);
    }
  }

  private List<String> relevanceTokens(String query) {
    Set<String> tokens = new LinkedHashSet<>();
    List<String> compactTokens = new ArrayList<>();
    for (String rawToken : query.split("[^\\p{L}\\p{N}]+")) {
      String token = stripGenericWords(normalize(rawToken));
      if (isUsefulToken(token)) {
        addKnownTerms(tokens, compactTokens, token);
        if (tokens.add(token)) {
          compactTokens.add(token);
        }
      }
    }
    for (String token : compactTokens) {
      if (token.length() >= 4) {
        for (int index = 0; index <= token.length() - 2; index += 1) {
          String bigram = token.substring(index, index + 2);
          if (isUsefulToken(bigram)) {
            tokens.add(bigram);
          }
        }
      }
    }
    return tokens.stream().toList();
  }

  private String stripGenericWords(String token) {
    String compact = token == null ? "" : token;
    for (String word : GENERIC_SEARCH_WORDS) {
      compact = compact.replace(normalize(word), "");
    }
    return compact;
  }

  private boolean isUsefulToken(String token) {
    return token != null && token.length() >= 2 && !GENERIC_SEARCH_WORDS.contains(token);
  }

  private boolean isCoreLearningToken(String token) {
    String normalizedToken = normalize(token);
    return CORE_LEARNING_TERMS.stream().map(this::normalize).anyMatch(normalizedToken::equals);
  }

  private void addKnownTerms(Set<String> tokens, List<String> compactTokens, String token) {
    for (String term : CORE_LEARNING_TERMS) {
      String normalizedTerm = normalize(term);
      if (!normalizedTerm.equals(token) && token.contains(normalizedTerm) && isUsefulToken(normalizedTerm)) {
        if (tokens.add(normalizedTerm)) {
          compactTokens.add(normalizedTerm);
        }
      }
    }
  }

  private String normalize(String value) {
    return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
  }

  private String buildDescription(String description, String author, int views, int durationSeconds) {
    List<String> parts = new ArrayList<>();
    if (!description.isBlank()) {
      parts.add(description.length() > 110 ? description.substring(0, 110) + "..." : description);
    }
    if (!author.isBlank()) {
      parts.add("UP: " + author);
    }
    if (views > 0) {
      parts.add("plays: " + views);
    }
    if (durationSeconds > 0) {
      parts.add("duration: " + formatDuration(durationSeconds));
    }
    return String.join(" | ", parts);
  }

  private int parseNumber(String raw) {
    if (raw == null || raw.isBlank()) {
      return 0;
    }
    String value = raw.trim().replace(",", "");
    try {
      if (value.endsWith("万")) {
        return (int) (Double.parseDouble(value.substring(0, value.length() - 1)) * 10000);
      }
      return (int) Double.parseDouble(value);
    } catch (NumberFormatException ignored) {
      return 0;
    }
  }

  private int parseDurationSeconds(String raw) {
    if (raw == null || raw.isBlank()) {
      return 0;
    }
    String[] parts = raw.split(":");
    int total = 0;
    for (String part : parts) {
      try {
        total = total * 60 + Integer.parseInt(part);
      } catch (NumberFormatException ignored) {
        return 0;
      }
    }
    return total;
  }

  private String formatDuration(int durationSeconds) {
    int minutes = durationSeconds / 60;
    int seconds = durationSeconds % 60;
    return minutes + ":" + String.format("%02d", seconds);
  }

  private int qualityScore(int views, int durationSeconds) {
    int score = 3;
    if (views >= 100_000) {
      score = 5;
    } else if (views >= 20_000) {
      score = 4;
    }
    if (durationSeconds > 0 && durationSeconds < 180) {
      score = Math.max(2, score - 1);
    }
    return score;
  }
}
