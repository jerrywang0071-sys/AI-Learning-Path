package com.knowledgepath.api.resource;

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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
public class YoutubeVideoSearchClient {
  private static final String SEARCH_ENDPOINT = "https://www.youtube.com/results?search_query=";
  private static final Pattern VIDEO_ID = Pattern.compile("\"videoId\"\\s*:\\s*\"([0-9A-Za-z_-]{11})\"");
  private static final Pattern TITLE_RUN = Pattern.compile("\"title\"\\s*:\\s*\\{\\s*\"runs\"\\s*:\\s*\\[\\s*\\{\\s*\"text\"\\s*:\\s*\"([^\"]+)\"");
  private static final Pattern TITLE_SIMPLE = Pattern.compile("\"title\"\\s*:\\s*\\{\\s*\"simpleText\"\\s*:\\s*\"([^\"]+)\"");
  private static final List<String> GENERIC_SEARCH_WORDS = List.of(
      "学习", "课程", "教程", "入门", "基础", "知识", "知识点", "内容", "方法", "阶段", "资源", "视频",
      "的", "之", "与", "和");
  private static final List<String> CORE_LEARNING_TERMS = List.of(
      "高等数学", "线性代数", "概率论", "微积分", "机器学习", "深度学习", "数据结构", "操作系统",
      "计算机网络", "导数", "极限", "积分", "函数", "矩阵", "向量", "概率", "统计", "算法",
      "react", "typescript", "spring", "boot", "python");

  private final AppProperties properties;
  private final SecureResourceHttpClient httpClient;

  public YoutubeVideoSearchClient(AppProperties properties, SecureResourceHttpClient httpClient) {
    this.properties = properties;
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
        String url = SEARCH_ENDPOINT + URLEncoder.encode(keyword, StandardCharsets.UTF_8);
        String body = httpClient.get(URI.create(url), Set.of("youtube.com"), "youtube");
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
    } catch (IOException | InterruptedException | RuntimeException exception) {
      if (exception instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      return combined;
    }
  }

  List<VerifiedVideoCandidate> parseResponse(String body, String query, int limit) {
    Set<String> seenIds = new LinkedHashSet<>();
    List<VerifiedVideoCandidate> videos = new ArrayList<>();
    Matcher matcher = VIDEO_ID.matcher(body);
    while (matcher.find() && videos.size() < limit) {
      String videoId = matcher.group(1);
      if (seenIds.contains(videoId)) {
        continue;
      }
      String title = titleNear(body, matcher.start());
      if (title.isBlank() || !looksRelevant(query, title)) {
        continue;
      }
      seenIds.add(videoId);
      String url = "https://www.youtube.com/watch?v=" + videoId;
      videos.add(new VerifiedVideoCandidate(
          title,
          "YouTube 公开视频搜索结果。",
          url,
          "YouTube",
          "verified-video,youtube," + videoId,
          4,
          0,
          0,
          "Verified from YouTube public search results with video id " + videoId + "."));
    }
    return videos;
  }

  private String titleNear(String body, int index) {
    int end = Math.min(body.length(), index + 4000);
    // Never attach the previous or next search result's title to this playback URL.
    Matcher nextId = VIDEO_ID.matcher(body).region(index + 1, end);
    if (nextId.find()) {
      end = nextId.start();
    }
    String window = body.substring(index, end);
    Matcher run = TITLE_RUN.matcher(window);
    if (run.find()) {
      return clean(run.group(1));
    }
    Matcher simple = TITLE_SIMPLE.matcher(window);
    return simple.find() ? clean(simple.group(1)) : "";
  }

  private String clean(String value) {
    return HtmlUtils.htmlUnescape(value == null ? "" : value)
        .replace("\\u0026", "&")
        .replace("\\\"", "\"")
        .replaceAll("\\s+", " ")
        .trim();
  }

  private boolean looksRelevant(String query, String text) {
    if (ResourceSearchTerms.flyBuck(query)) {
      return ResourceSearchTerms.flyBuck(text);
    }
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
    return ResourceSearchTerms.keywords(query, keywords, false);
  }

  private void addKeyword(Set<String> keywords, String keyword) {
    String normalized = keyword == null ? "" : keyword.replaceAll("\\s+", " ").trim();
    if (!normalized.isBlank()) {
      keywords.add(normalized);
    }
  }

  private List<String> relevanceTokens(String query) {
    Set<String> tokens = new LinkedHashSet<>();
    for (String rawToken : query.split("[^\\p{L}\\p{N}+#.]+")) {
      String token = stripGenericWords(normalize(rawToken));
      if (isUsefulToken(token)) {
        addKnownTerms(tokens, token);
        tokens.add(token);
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

  private void addKnownTerms(Set<String> tokens, String token) {
    for (String term : CORE_LEARNING_TERMS) {
      String normalizedTerm = normalize(term);
      if (!normalizedTerm.equals(token) && token.contains(normalizedTerm) && isUsefulToken(normalizedTerm)) {
        tokens.add(normalizedTerm);
      }
    }
  }

  private String normalize(String value) {
    return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
  }
}
