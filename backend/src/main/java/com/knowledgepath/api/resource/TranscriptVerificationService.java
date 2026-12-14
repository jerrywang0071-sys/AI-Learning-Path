package com.knowledgepath.api.resource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgepath.api.config.AppProperties;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Best-effort subtitle/transcript verification for video resources.
 *
 * <p>No subtitle is ever guessed: a video is only marked as
 * {@code AVAILABLE_FROM_TRANSCRIPT} when a provider endpoint returns a verifiable
 * subtitle/transcript payload. Every network failure or empty result falls back to
 * {@code UNAVAILABLE_NO_TRANSCRIPT}. Results are cached briefly so repeated searches
 * do not hammer provider endpoints.
 */
@Service
public class TranscriptVerificationService {
  private static final Set<String> BILIBILI_API_HOSTS = Set.of("api.bilibili.com");
  private static final Set<String> YOUTUBE_TIMEDTEXT_HOSTS = Set.of("video.google.com", "youtube.com");
  private static final Set<String> HDSLB_SUBTITLE_HOSTS = Set.of("hdslb.com");
  private static final Pattern BVID = Pattern.compile("(?i)BV[0-9A-Za-z]{8,}");
  private static final Pattern YOUTUBE_ID = Pattern.compile("[?&]v=([0-9A-Za-z_-]{11})");
  private static final Pattern YOUTUBE_SHORT_ID = Pattern.compile("^/?([0-9A-Za-z_-]{11})/?$");
  private static final Pattern YOUTUBE_TEXT_TAG = Pattern.compile("(?s)<text\\b[^>]*>(.*?)</text>");
  private static final Pattern HTML_TAG = Pattern.compile("(?s)<[^>]+>");
  private static final long CACHE_TTL_SECONDS = 30 * 60;
  private static final int CACHE_MAX_ENTRIES = 512;
  private static final long TEXT_CACHE_TTL_SECONDS = 30 * 60;
  private static final int TEXT_CACHE_MAX_ENTRIES = 256;

  private final AppProperties properties;
  private final SecureResourceHttpClient httpClient;
  private final ObjectMapper objectMapper;
  private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
  private final Map<String, TextCacheEntry> transcriptTextCache = new ConcurrentHashMap<>();

  public TranscriptVerificationService(
      AppProperties properties,
      SecureResourceHttpClient httpClient,
      ObjectMapper objectMapper) {
    this.properties = properties;
    this.httpClient = httpClient;
    this.objectMapper = objectMapper;
  }

  public boolean isEnabled() {
    return properties.getResources().isTranscriptVerificationEnabled();
  }

  /**
   * Enriches up to {@code transcriptMaxChecksPerQuery} video candidates per call.
   * Remaining candidates keep their current transcript state.
   */
  public List<ResourceCandidate> verifyTranscripts(List<ResourceCandidate> candidates) {
    if (!isEnabled()) {
      return candidates;
    }
    int budget = Math.max(0, properties.getResources().getTranscriptMaxChecksPerQuery());
    List<ResourceCandidate> enriched = new ArrayList<>(candidates.size());
    for (ResourceCandidate candidate : candidates) {
      if ("video".equalsIgnoreCase(candidate.type()) && budget > 0) {
        enriched.add(verify(candidate));
        budget--;
      } else {
        enriched.add(candidate);
      }
    }
    return enriched;
  }

  ResourceCandidate verify(ResourceCandidate candidate) {
    if (candidate == null || candidate.url() == null || candidate.url().isBlank()) {
      return candidate;
    }
    String url = candidate.url().trim();
    TranscriptResult result = cachedResult(url);
    if (result == null) {
      result = checkPlatform(url);
      cache.put(url, new CacheEntry(result, Instant.now()));
      trimCacheIfNeeded();
    }
    if (candidate.transcriptVerified() == result.verified()
        && candidate.summaryStatus().equals(result.summaryStatus())) {
      return candidate;
    }
    return new ResourceCandidate(
        candidate.resourceId(), candidate.type(), candidate.title(), candidate.description(), candidate.url(),
        candidate.platform(), candidate.tags(), candidate.qualityScore(), candidate.provider(),
        candidate.sourceType(), candidate.evidence(), candidate.contentTrusted(), result.verified(),
        result.summaryStatus(), candidate.viewCount(), candidate.durationSeconds(), candidate.persistedResource());
  }

  /**
   * Fetches a bounded, verifiable transcript text for the given video URL.
   *
   * <p>Returns {@code ""} when the platform is unsupported, the provider fails,
   * or no subtitle text can be extracted. The result is capped at
   * {@code transcriptSummaryMaxChars} so downstream consumers can safely feed it
   * into an AI summarizer after their own sanitization pass. Text results are
   * cached briefly to avoid hammering provider endpoints.
   */
  public String fetchTranscriptText(String url) {
    if (!isEnabled() || url == null || url.isBlank()) {
      return "";
    }
    String normalized = url.trim();
    TextCacheEntry cached = transcriptTextCache.get(normalized);
    if (cached != null) {
      if (Duration.between(cached.checkedAt(), Instant.now()).getSeconds() < TEXT_CACHE_TTL_SECONDS) {
        return cached.text();
      }
      transcriptTextCache.remove(normalized);
    }
    String text = fetchPlatformText(normalized);
    text = text == null ? "" : text;
    transcriptTextCache.put(normalized, new TextCacheEntry(text, Instant.now()));
    trimTextCacheIfNeeded();
    return text;
  }

  private TranscriptResult cachedResult(String url) {
    CacheEntry entry = cache.get(url);
    if (entry == null) {
      return null;
    }
    if (Duration.between(entry.checkedAt(), Instant.now()).getSeconds() >= CACHE_TTL_SECONDS) {
      cache.remove(url);
      return null;
    }
    return entry.result();
  }

  private void trimCacheIfNeeded() {
    if (cache.size() <= CACHE_MAX_ENTRIES) {
      return;
    }
    Instant cutoff = Instant.now().minus(Duration.ofSeconds(CACHE_TTL_SECONDS));
    cache.entrySet().removeIf(entry -> entry.getValue().checkedAt().isBefore(cutoff));
    if (cache.size() > CACHE_MAX_ENTRIES) {
      cache.clear();
    }
  }

  private void trimTextCacheIfNeeded() {
    if (transcriptTextCache.size() <= TEXT_CACHE_MAX_ENTRIES) {
      return;
    }
    Instant cutoff = Instant.now().minus(Duration.ofSeconds(TEXT_CACHE_TTL_SECONDS));
    transcriptTextCache.entrySet().removeIf(entry -> entry.getValue().checkedAt().isBefore(cutoff));
    if (transcriptTextCache.size() > TEXT_CACHE_MAX_ENTRIES) {
      transcriptTextCache.clear();
    }
  }

  private TranscriptResult checkPlatform(String url) {
    String host = hostOf(url);
    if (host != null && (host.equals("bilibili.com") || host.endsWith(".bilibili.com"))) {
      return checkBilibili(url);
    }
    if (host != null && (host.equals("youtube.com") || host.equals("youtu.be") || host.endsWith(".youtube.com"))) {
      return checkYoutube(url);
    }
    return TranscriptResult.unavailable();
  }

  private TranscriptResult checkBilibili(String url) {
    return bilibiliSubtitles(url) == null
        ? TranscriptResult.unavailable()
        : TranscriptResult.available();
  }

  private TranscriptResult checkYoutube(String url) {
    String videoId = youtubeVideoId(url);
    if (videoId == null) {
      return TranscriptResult.unavailable();
    }
    for (String endpoint : List.of(
        "https://video.google.com/timedtext?lang=zh&v=" + encode(videoId),
        "https://video.google.com/timedtext?lang=zh-Hans&v=" + encode(videoId),
        "https://www.youtube.com/api/timedtext?lang=zh&v=" + encode(videoId))) {
      try {
        String body = httpClient.get(
            URI.create(endpoint),
            YOUTUBE_TIMEDTEXT_HOSTS,
            "youtube-transcript",
            transcriptTimeout());
        if (hasTranscriptPayload(body)) {
          return TranscriptResult.available();
        }
      } catch (Exception exception) {
        if (exception instanceof InterruptedException) {
          Thread.currentThread().interrupt();
        }
        // Try the next endpoint; all failures end in UNAVAILABLE.
      }
    }
    return TranscriptResult.unavailable();
  }

  private boolean hasTranscriptPayload(String body) {
    if (body == null || body.isBlank()) {
      return false;
    }
    String trimmed = body.trim();
    return (trimmed.startsWith("<") && (trimmed.contains("<transcript") || trimmed.contains("<text")))
        || trimmed.startsWith("{\"events\"")
        || trimmed.startsWith("{\"wireMagic\"");
  }

  private String fetchPlatformText(String url) {
    String host = hostOf(url);
    if (host != null && (host.equals("bilibili.com") || host.endsWith(".bilibili.com"))) {
      return fetchBilibiliTranscriptText(url);
    }
    if (host != null && (host.equals("youtube.com") || host.equals("youtu.be") || host.endsWith(".youtube.com"))) {
      return fetchYoutubeTranscriptText(url);
    }
    return "";
  }

  private String fetchBilibiliTranscriptText(String url) {
    JsonNode subtitles = bilibiliSubtitles(url);
    if (subtitles == null) {
      return "";
    }
    for (JsonNode subtitle : subtitles) {
      String subtitleUrl = subtitle.path("subtitle_url").asText("").trim();
      if (subtitleUrl.isBlank()) {
        continue;
      }
      try {
        String body = httpClient.get(
            URI.create(normalizeSubtitleUrl(subtitleUrl)),
            HDSLB_SUBTITLE_HOSTS,
            "bilibili-transcript-text",
            transcriptTimeout());
        return parseBilibiliSubtitleJson(body);
      } catch (Exception exception) {
        if (exception instanceof InterruptedException) {
          Thread.currentThread().interrupt();
        }
        // Try the next subtitle track; all failures end in an empty text.
      }
    }
    return "";
  }

  private String fetchYoutubeTranscriptText(String url) {
    String videoId = youtubeVideoId(url);
    if (videoId == null) {
      return "";
    }
    for (String endpoint : List.of(
        "https://video.google.com/timedtext?lang=zh&v=" + encode(videoId),
        "https://video.google.com/timedtext?lang=zh-Hans&v=" + encode(videoId),
        "https://www.youtube.com/api/timedtext?lang=zh&v=" + encode(videoId))) {
      try {
        String body = httpClient.get(
            URI.create(endpoint),
            YOUTUBE_TIMEDTEXT_HOSTS,
            "youtube-transcript-text",
            transcriptTimeout());
        String text = parseYoutubeTimedText(body);
        if (!text.isBlank()) {
          return text;
        }
      } catch (Exception exception) {
        if (exception instanceof InterruptedException) {
          Thread.currentThread().interrupt();
        }
        // Try the next endpoint; all failures end in an empty text.
      }
    }
    return "";
  }

  private JsonNode bilibiliSubtitles(String url) {
    Matcher bvidMatcher = BVID.matcher(url);
    if (!bvidMatcher.find()) {
      return null;
    }
    String bvid = bvidMatcher.group();
    try {
      String viewBody = httpClient.get(
          URI.create("https://api.bilibili.com/x/web-interface/view?bvid=" + encode(bvid)),
          BILIBILI_API_HOSTS,
          "bilibili-transcript",
          transcriptTimeout());
      JsonNode view = objectMapper.readTree(viewBody);
      JsonNode cidNode = view.path("data").path("cid");
      if (cidNode.isMissingNode() || cidNode.isNull()) {
        return null;
      }
      String cid = cidNode.isNumber() ? cidNode.asText() : cidNode.asText();
      String playerBody = httpClient.get(
          URI.create("https://api.bilibili.com/x/player/v2?bvid=" + encode(bvid) + "&cid=" + encode(cid)),
          BILIBILI_API_HOSTS,
          "bilibili-transcript",
          transcriptTimeout());
      JsonNode subtitles = objectMapper.readTree(playerBody).path("data").path("subtitle").path("subtitles");
      return subtitles.isArray() && !subtitles.isEmpty() ? subtitles : null;
    } catch (Exception exception) {
      if (exception instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      return null;
    }
  }

  private String parseBilibiliSubtitleJson(String body) {
    if (body == null || body.isBlank()) {
      return "";
    }
    try {
      JsonNode root = objectMapper.readTree(body);
      JsonNode items = root.isArray() ? root : root.path("body");
      if (!items.isArray()) {
        return "";
      }
      StringBuilder text = new StringBuilder();
      for (JsonNode item : items) {
        String line = cleanSubtitleLine(item.path("content").asText(""));
        if (line.isBlank()) {
          continue;
        }
        if (text.length() > 0) {
          text.append('\n');
        }
        text.append(line);
        if (text.length() >= transcriptSummaryMaxChars()) {
          break;
        }
      }
      return limit(text.toString(), transcriptSummaryMaxChars());
    } catch (Exception exception) {
      return "";
    }
  }

  private String parseYoutubeTimedText(String body) {
    if (body == null || body.isBlank()) {
      return "";
    }
    if (body.trim().startsWith("{")) {
      return parseYoutubeTimedTextJson(body);
    }
    Matcher matcher = YOUTUBE_TEXT_TAG.matcher(body);
    StringBuilder text = new StringBuilder();
    while (matcher.find()) {
      String line = cleanSubtitleLine(matcher.group(1));
      if (line.isBlank()) {
        continue;
      }
      if (text.length() > 0) {
        text.append('\n');
      }
      text.append(line);
      if (text.length() >= transcriptSummaryMaxChars()) {
        break;
      }
    }
    return limit(text.toString(), transcriptSummaryMaxChars());
  }

  private String parseYoutubeTimedTextJson(String body) {
    try {
      JsonNode root = objectMapper.readTree(body);
      JsonNode events = root.path("events");
      if (!events.isArray()) {
        return "";
      }
      StringBuilder text = new StringBuilder();
      for (JsonNode event : events) {
        JsonNode segs = event.path("segs");
        if (!segs.isArray()) {
          continue;
        }
        for (JsonNode seg : segs) {
          String line = cleanSubtitleLine(seg.path("utf8").asText(""));
          if (line.isBlank()) {
            continue;
          }
          if (text.length() > 0) {
            text.append('\n');
          }
          text.append(line);
          if (text.length() >= transcriptSummaryMaxChars()) {
            break;
          }
        }
        if (text.length() >= transcriptSummaryMaxChars()) {
          break;
        }
      }
      return limit(text.toString(), transcriptSummaryMaxChars());
    } catch (Exception exception) {
      return "";
    }
  }

  private String cleanSubtitleLine(String value) {
    if (value == null) {
      return "";
    }
    String cleaned = HTML_TAG.matcher(value).replaceAll(" ");
    cleaned = cleaned
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replaceAll("\\s+", " ")
        .trim();
    return cleaned;
  }

  private String normalizeSubtitleUrl(String value) {
    if (value.startsWith("//")) {
      return "https:" + value;
    }
    if (value.startsWith("http://")) {
      return "https://" + value.substring("http://".length());
    }
    return value;
  }

  private String limit(String value, int maxChars) {
    if (value == null) {
      return "";
    }
    return value.length() <= maxChars ? value : value.substring(0, maxChars);
  }

  private int transcriptSummaryMaxChars() {
    return Math.max(1, properties.getResources().getTranscriptSummaryMaxChars());
  }

  private Duration transcriptTimeout() {
    return Duration.ofSeconds(Math.max(1, properties.getResources().getTranscriptCheckTimeoutSeconds()));
  }

  private String youtubeVideoId(String url) {
    Matcher query = YOUTUBE_ID.matcher(url);
    if (query.find()) {
      return query.group(1);
    }
    String host = hostOf(url);
    if (host != null && host.equals("youtu.be")) {
      String path = URI.create(url).getPath();
      Matcher shortId = YOUTUBE_SHORT_ID.matcher(path == null ? "" : path);
      return shortId.matches() ? shortId.group(1) : null;
    }
    return null;
  }

  private String hostOf(String url) {
    try {
      String host = URI.create(url).getHost();
      return host == null ? null : host.toLowerCase(Locale.ROOT);
    } catch (Exception exception) {
      return null;
    }
  }

  private String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private record TranscriptResult(boolean verified, String summaryStatus) {
    static TranscriptResult available() {
      return new TranscriptResult(true, ResourceCandidate.SUMMARY_AVAILABLE);
    }

    static TranscriptResult unavailable() {
      return new TranscriptResult(false, ResourceCandidate.SUMMARY_NO_TRANSCRIPT);
    }
  }

  private record CacheEntry(TranscriptResult result, Instant checkedAt) {
  }

  private record TextCacheEntry(String text, Instant checkedAt) {
  }
}
