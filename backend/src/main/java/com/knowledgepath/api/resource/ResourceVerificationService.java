package com.knowledgepath.api.resource;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.config.AppProperties;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class ResourceVerificationService {
  private static final Set<String> ALLOWED_DOMAINS = Set.of(
      "bilibili.com", "youtube.com", "youtu.be", "icourse163.org", "xuetangx.com", "smartedu.cn",
      "freecodecamp.org", "developer.mozilla.org", "kaggle.com", "developers.google.com", "python.org",
      "react.dev", "vuejs.org", "pytorch.org", "tensorflow.org", "scikit-learn.org", "javascript.info",
      "runoob.com", "liaoxuefeng.com", "spring.io", "wikipedia.org");
  private static final Set<String> OFFICIAL_TEXT_DOMAINS = Set.of(
      "developer.mozilla.org", "developers.google.com", "python.org", "react.dev", "vuejs.org", "pytorch.org",
      "tensorflow.org", "scikit-learn.org", "spring.io", "wikipedia.org", "smartedu.cn");
  private static final Pattern SEARCH_URL = Pattern.compile(
      "(?i)(/search|search_|results\\?search_query=|[?&](keyword|query|q|search)=|/s\\?)");
  private static final Pattern PAID_RESOURCE_TEXT = Pattern.compile(
      "(?i)(￥|¥|\\bpaid\\b|proprietary|付费|收费|价格|专有课程)");
  private static final Pattern BILIBILI_VIDEO_PATH = Pattern.compile("^/video/(BV[0-9A-Za-z]+)", Pattern.CASE_INSENSITIVE);
  private static final Set<String> GENERIC_TOPIC_WORDS = Set.of(
      "学习", "课程", "教程", "入门", "基础", "知识", "知识点", "内容", "方法", "阶段", "资源", "视频",
      "的", "之", "与", "和", "意义", "心灵", "准备", "启程", "旅程", "之旅", "星空", "直觉", "理性",
      "诗篇", "篇章", "之舞");
  private static final List<String> CORE_LEARNING_TERMS = List.of(
      "高等数学", "线性代数", "概率论", "微积分", "机器学习", "深度学习", "数据结构", "操作系统",
      "计算机网络", "导数", "极限", "积分", "函数", "矩阵", "向量", "概率", "统计", "算法");

  private final AppProperties properties;
  private final SecureResourceHttpClient httpClient;

  public ResourceVerificationService(AppProperties properties, SecureResourceHttpClient httpClient) {
    this.properties = properties;
    this.httpClient = httpClient;
  }

  public Verification verifyImported(ResourceDtos.ResourceRequest request) {
    Verification structural = verifyStructure(
        request.type(), request.title(), request.description(), request.url(), request.tags());
    if (properties.getResources().isAccessibilityCheckEnabled()) {
      verifyAccessible(structural.uri());
    }
    return structural.withNote("已校验 HTTPS 白名单直达页与可访问性。");
  }

  public Verification verifyAiResource(String nodeTopic, String type, String title, String description, String url) {
    Verification structural = verifyStructure(type, title, description, url, nodeTopic);
    if (properties.getResources().isAccessibilityCheckEnabled()) {
      verifyAccessible(structural.uri());
    }
    return structural.withNote("已校验 AI 推荐资源的 HTTPS 白名单直达页。");
  }

  public Verification verifyBilibiliCandidate(String topic, VerifiedVideoCandidate candidate) {
    return verifyVideoCandidate(topic, candidate);
  }

  public Verification verifyVideoCandidate(String topic, VerifiedVideoCandidate candidate) {
    Verification structural = verifyStructure(
        "video", candidate.title(), candidate.description(), candidate.url(), topic);
    return structural.withNote(candidate.verificationNote() == null || candidate.verificationNote().isBlank()
        ? "已由公开视频搜索结果解析为真实播放页。"
        : candidate.verificationNote());
  }

  public boolean isCachedResourceEligible(LearningResource resource, String topic) {
    if (!resource.isVerified()) {
      return false;
    }
    try {
      verifyStructure(resource.getType(), resource.getTitle(), resource.getDescription(), resource.getUrl(), topic);
      return true;
    } catch (BadRequestException exception) {
      return false;
    }
  }

  public boolean isSafeProviderCandidate(String url, String title, String description, String topic) {
    try {
      verifyStructure("article", title, description, url, topic);
      return true;
    } catch (BadRequestException exception) {
      return false;
    }
  }

  public boolean isOfficialTextHost(String url) {
    try {
      String host = URI.create(url == null ? "" : url).getHost();
      String normalized = host == null ? "" : host.toLowerCase(Locale.ROOT);
      return OFFICIAL_TEXT_DOMAINS.stream()
          .anyMatch(domain -> normalized.equals(domain) || normalized.endsWith("." + domain));
    } catch (Exception exception) {
      return false;
    }
  }

  private Verification verifyStructure(String type, String title, String description, String url, String topic) {
    URI uri;
    try {
      uri = URI.create(url == null ? "" : url.trim());
    } catch (IllegalArgumentException exception) {
      throw new BadRequestException("资源链接格式无效");
    }
    if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
      throw new BadRequestException("资源链接必须使用 HTTPS");
    }
    if (!isAllowedHost(uri.getHost())) {
      throw new BadRequestException("资源链接不在免费主流平台白名单中");
    }
    if (isPaidOrClosedResource(uri, title, description)) {
      throw new BadRequestException("资源必须是免费公开内容，不能是付费课或封闭课程");
    }
    if (SEARCH_URL.matcher(uri.toString()).find()) {
      throw new BadRequestException("资源链接必须是可直接打开的内容页，不能是搜索页");
    }
    URI normalizedUri = normalizeResourceUri(uri);
    if ("video".equalsIgnoreCase(type) && !isDirectVideo(normalizedUri.toString())) {
      throw new BadRequestException("视频资源必须是 B站或 YouTube 的直达播放页");
    }
    if (!isTopicRelevant(topic, title, description, normalizedUri.toString())) {
      throw new BadRequestException("资源内容与当前主题不匹配");
    }
    return new Verification(normalizedUri, "已通过结构校验。");
  }

  private void verifyAccessible(URI uri) {
    try {
      httpClient.get(uri, ALLOWED_DOMAINS, "resource-accessibility");
    } catch (BadRequestException exception) {
      throw exception;
    } catch (Exception exception) {
      if (exception instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      throw new BadRequestException("资源直达页暂时无法访问");
    }
  }

  private boolean isAllowedHost(String host) {
    String normalized = host == null ? "" : host.toLowerCase(Locale.ROOT);
    return ALLOWED_DOMAINS.stream().anyMatch(domain ->
        normalized.equals(domain) || normalized.endsWith("." + domain));
  }

  private boolean isPaidOrClosedResource(URI uri, String title, String description) {
    String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
    if (host.equals("kaoyan.icourse163.org") || host.endsWith(".kaoyan.icourse163.org")) {
      return true;
    }
    String text = String.join(" ", uri.toString(), title == null ? "" : title, description == null ? "" : description);
    return PAID_RESOURCE_TEXT.matcher(text).find();
  }

  private boolean isDirectVideo(String url) {
    return url.matches("(?i)^https://(www\\.)?bilibili\\.com/video/BV[0-9A-Za-z]+/?(?:[?#].*)?$")
        || url.matches("(?i)^https://(www\\.)?youtube\\.com/watch\\?v=[0-9A-Za-z_-]+.*$")
        || url.matches("(?i)^https://youtu\\.be/[0-9A-Za-z_-]+.*$");
  }

  private URI normalizeResourceUri(URI uri) {
    String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
    Matcher bilibiliVideo = BILIBILI_VIDEO_PATH.matcher(uri.getPath() == null ? "" : uri.getPath());
    if ((host.equals("bilibili.com") || host.endsWith(".bilibili.com")) && bilibiliVideo.find()) {
      String cleanUrl = "https://www.bilibili.com/video/" + bilibiliVideo.group(1);
      String page = queryParam(uri.getRawQuery(), "p");
      if (page != null && page.matches("\\d+")) {
        cleanUrl += "?p=" + page;
      }
      return URI.create(cleanUrl);
    }
    return uri;
  }

  private String queryParam(String rawQuery, String key) {
    if (rawQuery == null || rawQuery.isBlank()) {
      return null;
    }
    for (String part : rawQuery.split("&")) {
      int equals = part.indexOf('=');
      String name = equals >= 0 ? part.substring(0, equals) : part;
      if (key.equals(name)) {
        return equals >= 0 ? part.substring(equals + 1) : "";
      }
    }
    return null;
  }

  private boolean isTopicRelevant(String topic, String title, String description, String url) {
    if (topic == null || topic.isBlank()) {
      return true;
    }
    if (ResourceSearchTerms.flyBuck(topic)) {
      // Old YouTube rows echoed the search term as their entire description.
      // An echo must never turn an unrelated Flyback result into a Fly-Buck match.
      return ResourceSearchTerms.flyBuck(title)
          || (description != null && !description.startsWith("YouTube verified search result for ")
          && ResourceSearchTerms.flyBuck(description));
    }
    String text = normalize(title) + normalize(description) + normalize(url);
    List<String> tokens = relevanceTokens(topic);
    List<String> coreTokens = tokens.stream()
        .filter(this::isCoreLearningToken)
        .toList();
    if (!coreTokens.isEmpty()) {
      return coreTokens.stream().map(this::normalize).anyMatch(text::contains);
    }
    boolean hasUsefulToken = false;
    for (String token : tokens) {
      String normalized = normalize(token);
      if (normalized.length() < 2) {
        continue;
      }
      hasUsefulToken = true;
      if (text.contains(normalized)) {
        return true;
      }
    }
    return !hasUsefulToken;
  }

  private List<String> relevanceTokens(String topic) {
    List<String> tokens = new java.util.ArrayList<>();
    for (String token : topic.split("[\\s,，。/\\\\|+_-]+")) {
      String normalized = normalize(token);
      addKnownTerms(tokens, normalized);
      if (isUsefulTopicWord(normalized)) {
        tokens.add(normalized);
      }
      String withoutGenericWords = normalized;
      for (String genericWord : GENERIC_TOPIC_WORDS) {
        withoutGenericWords = withoutGenericWords.replace(genericWord, "");
      }
      if (isUsefulTopicWord(withoutGenericWords)) {
        tokens.add(withoutGenericWords);
      }
      if (withoutGenericWords.length() >= 4) {
        for (int index = 0; index <= withoutGenericWords.length() - 2; index += 1) {
          String bigram = withoutGenericWords.substring(index, index + 2);
          if (isUsefulTopicWord(bigram) && bigram.chars().noneMatch(character -> character == '与' || character == '和')) {
            tokens.add(bigram);
          }
        }
      }
    }
    return tokens.stream().distinct().toList();
  }

  private boolean isUsefulTopicWord(String token) {
    return token != null && token.length() >= 2 && !GENERIC_TOPIC_WORDS.contains(token);
  }

  private void addKnownTerms(List<String> tokens, String token) {
    for (String term : CORE_LEARNING_TERMS) {
      String normalizedTerm = normalize(term);
      if (!normalizedTerm.equals(token) && token.contains(normalizedTerm) && isUsefulTopicWord(normalizedTerm)) {
        tokens.add(normalizedTerm);
      }
    }
  }

  private boolean isCoreLearningToken(String token) {
    String normalizedToken = normalize(token);
    return CORE_LEARNING_TERMS.stream().map(this::normalize).anyMatch(normalizedToken::equals);
  }

  private String normalize(String value) {
    return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
  }

  public record Verification(URI uri, String note) {
    Verification withNote(String nextNote) {
      return new Verification(uri, nextNote);
    }
  }
}
