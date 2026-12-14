package com.knowledgepath.api.quality;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class ResourceMatchService {
  private static final Set<String> DEFAULT_GENERIC_TERMS = Set.of(
      "学习", "课程", "教程", "入门", "基础", "知识", "知识点", "内容", "方法", "阶段", "资源", "视频",
      "公开课", "路径", "中文", "的", "之", "与", "和");
  private static final List<String> COMMON_CORE_TERMS = List.of(
      "高等数学", "线性代数", "概率论", "微积分", "机器学习", "深度学习", "数据结构", "操作系统",
      "计算机网络", "条件概率", "贝叶斯", "全概率", "导数", "极限", "积分", "函数", "矩阵", "向量",
      "概率", "统计", "算法", "react", "typescript", "springboot", "spring", "boot", "a/b", "ab");
  private static final Pattern ALPHA_NUMERIC = Pattern.compile("[a-z0-9+#.]{2,}", Pattern.CASE_INSENSITIVE);

  // Separators used to detect combined-node titles (e.g. "A 与 B", "React and TypeScript").
  // Chinese conjunctions match by character. English conjunctions (and/or/vs) require
  // word-boundary anchors so that "random" (which contains the substring "and") is not
  // falsely treated as a combined node. The ampersand & is a conjunction symbol.
  private static final Pattern COMBINED_SEPARATOR = Pattern.compile(
      "[与和、]|\\band\\b|\\bor\\b|\\bvs\\b|&", Pattern.CASE_INSENSITIVE);

  private final TopicProfileService topicProfileService;

  public ResourceMatchService(TopicProfileService topicProfileService) {
    this.topicProfileService = topicProfileService;
  }

  public boolean isStrongResourceMatch(String topic, String nodeTitle, String resourceTitle, String resourceDescription) {
    String resourceText = normalize(resourceTitle + " " + resourceDescription);
    if (resourceText.isBlank()) {
      return false;
    }
    Optional<TopicProfileService.TopicProfile> profile = topicProfileService.resolve(topic);
    if (profile.isPresent() && violatesConflict(profile.get(), nodeTitle, resourceText)) {
      return false;
    }
    if (profile.isPresent() && hasExcludedResourceTitleTerm(profile.get(), resourceTitle)) {
      return false;
    }

    List<String> nodeTerms = coreTerms(profile.orElse(null), nodeTitle);
    String nodeCore = stripGeneric(profile.orElse(null), nodeTitle);
    int threshold = profile.map(value -> Math.max(1, value.resourceMatch.minCoreTokenHits)).orElse(2);
    if (nodeCore.length() >= 2 && resourceText.contains(nodeCore)) {
      if (requiresTitleSignal(nodeTitle, nodeCore, nodeTerms, threshold)) {
        String normalizedTitle = normalize(resourceTitle);
        if (!titleHasEnoughHits(nodeTitle, nodeCore, nodeTerms, normalizedTitle)) {
          return false;
        }
      }
      return true;
    }
    int hits = countHits(nodeTerms, resourceText);
    if (hits >= Math.min(threshold, Math.max(1, nodeTerms.size()))) {
      if (requiresTitleSignal(nodeTitle, nodeCore, nodeTerms, threshold)) {
        String normalizedTitle = normalize(resourceTitle);
        if (!titleHasEnoughHits(nodeTitle, nodeCore, nodeTerms, normalizedTitle)) {
          return false;
        }
      }
      return true;
    }
    boolean allowTopicFallback = profile.map(value -> value.resourceMatch.allowTopicFallbackWhenNodeWeak).orElse(true);
    if (allowTopicFallback && nodeTerms.size() < 2) {
      List<String> topicTerms = coreTerms(profile.orElse(null), topic);
      if (!topicTerms.isEmpty()) {
        return countHits(topicTerms, resourceText) > 0;
      }
      // Only be fully lenient for genuinely unconfigured topics.
      // When a profile IS present but all its alias terms were stripped as generic,
      // fall through to the stricter nodeTerms check instead.
      if (profile.isEmpty()) {
        return true;
      }
    }
    return nodeTerms.isEmpty();
  }

  private boolean requiresTitleSignal(String nodeTitle, String nodeCore, List<String> nodeTerms, int threshold) {
    return !nodeTerms.isEmpty()
        && (isCombinedNode(nodeTitle) || nodeCore.length() <= 6 || nodeTerms.size() <= 2 || threshold <= 1);
  }

  private boolean hasExcludedResourceTitleTerm(TopicProfileService.TopicProfile profile, String resourceTitle) {
    String normalized = normalize(resourceTitle);
    return profile.resourceMatch.excludedResourceTitleTerms.stream()
        .map(this::normalize)
        .anyMatch(term -> !term.isBlank() && normalized.contains(term));
  }

  private boolean titleHasEnoughHits(String nodeTitle, String nodeCore, List<String> nodeTerms, String normalizedTitle) {
    if (isCombinedNode(nodeTitle)) {
      List<String> sides = extractCombinedSides(nodeTitle);
      if (sides.size() >= 2) {
        // True combined node: resource title must cover ≥2 distinct sides.
        return countSidesCoveredInTitle(sides, nodeTerms, normalizedTitle) >= 2;
      }
      // Degenerate: a separator character is embedded in a single-concept word
      // (e.g. "调和级数" where "和" is part of "调和", not a conjunction).
      // The ≥2-char filter dropped the fragment, leaving only 1 side.
      // Use the normalized node title directly (with its "separator" intact)
      // rather than the stripped nodeCore — stripping would remove the very
      // character that makes the concept recognizable in the resource title.
      String normalizedNodeTitle = normalize(nodeTitle);
      if (normalizedNodeTitle.length() >= 2 && normalizedTitle.contains(normalizedNodeTitle)) {
        return true;
      }
      if (nodeCore.length() >= 2 && normalizedTitle.contains(nodeCore)) {
        return true;
      }
      return false;
    }
    return countHits(nodeTerms, normalizedTitle) >= 1;
  }

  // Count how many distinct conceptual sides of a combined node are covered
  // by the resource title. Caller guarantees sides.size() >= 2.
  // A side is "covered" when the title contains either the side's full text
  // (after stripping structural particles 的/之) or a known term that is
  // unique to that side. Terms shared across ≥2 sides do NOT count.
  private int countSidesCoveredInTitle(List<String> sides, List<String> nodeTerms, String normalizedTitle) {

    // Pre-identify terms that appear in ≥2 sides — these shared terms
    // cannot distinguish which side is covered and must be excluded.
    Set<String> sharedTerms = new java.util.HashSet<>();
    for (int i = 0; i < sides.size(); i++) {
      for (int j = i + 1; j < sides.size(); j++) {
        for (String term : nodeTerms) {
          if (term.length() >= 2 && sides.get(i).contains(term) && sides.get(j).contains(term)) {
            sharedTerms.add(term);
          }
        }
      }
    }

    int covered = 0;
    for (String side : sides) {
      // Direct match: the side text (with structural particles stripped)
      // appears verbatim in the resource title.
      String stripped = side.replace("的", "").replace("之", "");
      if (stripped.length() >= 2 && normalizedTitle.contains(stripped)) {
        covered += 1;
        continue;
      }
      // Term match: a non-shared nodeTerm that belongs to this side
      // also appears in the resource title.
      for (String term : nodeTerms) {
        if (term.length() < 2 || sharedTerms.contains(term)) {
          continue;
        }
        if (side.contains(term) && normalizedTitle.contains(term)) {
          covered += 1;
          break;
        }
      }
    }
    return covered;
  }

  // Split a combined node title by its conjunction / enumeration characters
  // (与/和/、/and/or/vs/&), normalize each side, and return those with ≥2
  // characters. Each returned side is a core concept.
  private List<String> extractCombinedSides(String nodeTitle) {
    List<String> sides = new ArrayList<>();
    for (String side : COMBINED_SEPARATOR.split(nodeTitle)) {
      String normalized = normalize(side);
      if (normalized.length() >= 2) {
        sides.add(normalized);
      }
    }
    return sides;
  }

  private boolean isCombinedNode(String nodeTitle) {
    return COMBINED_SEPARATOR.matcher(nodeTitle).find();
  }

  private boolean violatesConflict(TopicProfileService.TopicProfile profile, String nodeTitle, String normalizedResourceText) {
    String normalizedNodeTitle = normalize(nodeTitle);
    for (TopicProfileService.ConflictGroup group : profile.conflictGroups) {
      boolean nodeHasTerm = containsAny(normalizedNodeTitle, group.terms);
      boolean nodeHasConflict = containsAny(normalizedNodeTitle, group.conflicts);
      boolean resourceHasTerm = containsAny(normalizedResourceText, group.terms);
      boolean resourceHasConflict = containsAny(normalizedResourceText, group.conflicts);
      if (nodeHasTerm && resourceHasConflict && !resourceHasTerm) {
        return true;
      }
      if (nodeHasConflict && resourceHasTerm && !resourceHasConflict) {
        return true;
      }
    }
    return false;
  }

  private boolean containsAny(String normalizedText, List<String> terms) {
    return terms.stream().map(this::normalize).anyMatch(term -> !term.isBlank() && normalizedText.contains(term));
  }

  private int countHits(List<String> terms, String normalizedResourceText) {
    int hits = 0;
    StringBuilder remaining = new StringBuilder(normalizedResourceText);
    // Terms are sorted by length descending (from knownTerms). Process longest
    // first so shorter substring terms don't double-count the same span.
    for (String term : terms) {
      if (term.length() >= 2) {
        int index = remaining.indexOf(term);
        if (index >= 0) {
          hits += 1;
          // Blank out the matched span to prevent substring double-counting.
          for (int pos = index; pos < index + term.length(); pos += 1) {
            remaining.setCharAt(pos, ' ');
          }
        }
      }
    }
    return hits;
  }

  private List<String> coreTerms(TopicProfileService.TopicProfile profile, String value) {
    String normalized = stripGeneric(profile, value);
    if (normalized.isBlank()) {
      return List.of();
    }
    Set<String> terms = new LinkedHashSet<>();
    for (String term : knownTerms(profile)) {
      String normalizedTerm = normalize(term);
      if (normalizedTerm.length() >= 2 && normalized.contains(normalizedTerm)) {
        terms.add(normalizedTerm);
      }
    }
    Matcher matcher = ALPHA_NUMERIC.matcher(normalized);
    while (matcher.find()) {
      terms.add(matcher.group().toLowerCase());
    }
    if (terms.isEmpty() && normalized.length() <= 8) {
      terms.add(normalized);
    }
    if (terms.isEmpty() && normalized.length() >= 4) {
      for (int index = 0; index <= normalized.length() - 2; index += 1) {
        terms.add(normalized.substring(index, index + 2));
      }
    }
    return new ArrayList<>(terms);
  }

  private List<String> knownTerms(TopicProfileService.TopicProfile profile) {
    Set<String> terms = new LinkedHashSet<>(COMMON_CORE_TERMS);
    if (profile != null) {
      terms.addAll(profile.keywords);
      for (TopicProfileService.CoverageGroup group : profile.coverageGroups) {
        terms.addAll(group.requiredTerms);
        terms.addAll(group.optionalTerms);
      }
      for (TopicProfileService.ConflictGroup group : profile.conflictGroups) {
        terms.addAll(group.terms);
        terms.addAll(group.conflicts);
      }
    }
    return terms.stream()
        .filter(term -> !isGeneric(profile, term))
        .sorted((left, right) -> Integer.compare(normalize(right).length(), normalize(left).length()))
        .toList();
  }

  private String stripGeneric(TopicProfileService.TopicProfile profile, String value) {
    String result = normalize(value);
    for (String generic : genericTerms(profile)) {
      result = result.replace(normalize(generic), "");
    }
    if (profile != null) {
      for (String alias : profile.topicAliases) {
        String normalizedAlias = normalize(alias);
        if (normalizedAlias.length() >= 4) {
          result = result.replace(normalizedAlias, "");
        }
      }
    }
    return result;
  }

  private Set<String> genericTerms(TopicProfileService.TopicProfile profile) {
    Set<String> terms = new LinkedHashSet<>(DEFAULT_GENERIC_TERMS);
    if (profile != null) {
      terms.addAll(profile.genericTerms);
    }
    return terms;
  }

  private boolean isGeneric(TopicProfileService.TopicProfile profile, String term) {
    String normalized = normalize(term);
    return normalized.isBlank() || genericTerms(profile).stream().map(this::normalize).anyMatch(normalized::equals);
  }

  private String normalize(String value) {
    return value == null ? "" : value.toLowerCase().replaceAll("\\s+", "");
  }
}
