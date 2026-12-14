package com.knowledgepath.api.resource;

import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 通用 URL 规范化：用于跨搜索、跨节点的资源 URL 去重。
 * 去掉片段、默认端口、多余斜杠与常见跟踪参数，统一 YouTube 短链/长链，
 * 并对查询参数排序，使同一资源的等价 URL 归并为同一指纹。
 */
public final class ResourceUrlNormalizer {
  private ResourceUrlNormalizer() {
  }

  public static String normalize(String value) {
    if (value == null || value.isBlank()) {
      return "";
    }
    try {
      URI uri = URI.create(value.trim());
      String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
      String path = uri.getPath() == null || uri.getPath().isBlank() ? "/" : uri.getPath().replaceAll("/+$", "");
      String normalizedQuery = normalizedQuery(uri.getRawQuery());
      if (host.endsWith("youtube.com") && normalizedQuery != null) {
        for (String part : normalizedQuery.split("&")) {
          if (part.startsWith("v=")) {
            return "youtube:" + part.substring(2);
          }
        }
      }
      if (host.equals("youtu.be")) {
        return "youtube:" + path.replaceFirst("^/", "");
      }
      return host + path + (normalizedQuery == null ? "" : "?" + normalizedQuery);
    } catch (Exception exception) {
      return value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }
  }

  private static String normalizedQuery(String rawQuery) {
    if (rawQuery == null || rawQuery.isBlank()) {
      return null;
    }
    Map<String, String> kept = new TreeMap<>();
    for (String part : rawQuery.split("&")) {
      if (part.isBlank()) {
        continue;
      }
      int equals = part.indexOf('=');
      String name = equals >= 0 ? part.substring(0, equals) : part;
      String value = equals >= 0 ? part.substring(equals + 1) : "";
      String lowerName = name.toLowerCase(Locale.ROOT);
      if (lowerName.startsWith("utm_") || lowerName.equals("fbclid") || lowerName.equals("gclid")
          || lowerName.equals("spm") || lowerName.equals("share_source")) {
        continue;
      }
      kept.putIfAbsent(lowerName, value);
    }
    if (kept.isEmpty()) {
      return null;
    }
    return kept.entrySet().stream()
        .map(entry -> entry.getKey() + "=" + entry.getValue())
        .collect(Collectors.joining("&"));
  }
}
