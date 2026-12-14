package com.knowledgepath.api.quiz;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Validates the machine-readable result returned by the independent AI quiz reviewer.
 *
 * <p>This class deliberately contains no domain facts or keyword catalogue. Every current or
 * future domain uses the same review contract. Local code only verifies that the
 * reviewer made an explicit, complete decision; factual and semantic judgement belongs to the
 * configured model. Missing, malformed and uncertain decisions fail closed.
 */
public final class FactAssertionValidator {
  private static final Set<String> ALLOWED_ISSUE_CODES = Set.of(
      "FACTUAL_ERROR",
      "AMBIGUOUS_STEM",
      "MULTIPLE_CORRECT",
      "NO_CORRECT_ANSWER",
      "IRRELEVANT_TO_SCOPE",
      "IMPLAUSIBLE_DISTRACTOR",
      "INCONSISTENT_EXPLANATION",
      "INSUFFICIENT_CONTEXT",
      "UNVERIFIABLE_CLAIM",
      "OTHER");

  private FactAssertionValidator() {
  }

  /**
   * Returns contract violations. An empty list means every item was explicitly approved.
   * Any unknown or missing value is a rejection rather than an implicit pass.
   */
  public static List<String> violations(Map<String, Object> review, int expectedQuestionCount) {
    List<String> violations = new ArrayList<>();
    if (review == null) {
      return List.of("审查结果为空");
    }

    String overall = normalized(review.get("verdict"));
    if (!"PASS".equals(overall)) {
      violations.add("总体结论不是 PASS：" + display(overall));
    }

    Object rawItems = review.get("items");
    if (!(rawItems instanceof List<?> items) || items.size() != expectedQuestionCount) {
      violations.add("审查项数量必须为 " + expectedQuestionCount);
      return violations;
    }

    Set<Integer> seenIndexes = new HashSet<>();
    for (Object rawItem : items) {
      if (!(rawItem instanceof Map<?, ?> item)) {
        violations.add("审查项格式无效");
        continue;
      }
      Integer index = integer(item.get("questionIndex"));
      if (index == null || index < 0 || index >= expectedQuestionCount || !seenIndexes.add(index)) {
        violations.add("审查项 questionIndex 无效或重复");
        continue;
      }
      String verdict = normalized(item.get("verdict"));
      if (!"PASS".equals(verdict)) {
        violations.add("第 " + (index + 1) + " 题未通过：" + safeReason(item, verdict));
      }
      validateIssueCodes(item.get("issueCodes"), index, verdict, violations);
      if (!"PASS".equals(verdict) && string(item.get("safeReason")).isBlank()) {
        violations.add("第 " + (index + 1) + " 题拒绝或不确定时必须提供安全原因");
      }
    }
    if (seenIndexes.size() != expectedQuestionCount) {
      violations.add("审查结果没有覆盖全部题目");
    }
    return List.copyOf(violations);
  }

  private static void validateIssueCodes(
      Object rawCodes, Integer index, String verdict, List<String> violations) {
    if (!(rawCodes instanceof List<?> codes)) {
      violations.add("第 " + (index + 1) + " 题缺少 issueCodes 数组");
      return;
    }
    if ("PASS".equals(verdict) && !codes.isEmpty()) {
      violations.add("第 " + (index + 1) + " 题通过时不得包含问题代码");
    }
    if (!"PASS".equals(verdict) && codes.isEmpty()) {
      violations.add("第 " + (index + 1) + " 题未通过时必须包含问题代码");
    }
    for (Object rawCode : codes) {
      String code = normalized(rawCode);
      if (!ALLOWED_ISSUE_CODES.contains(code)) {
        violations.add("第 " + (index + 1) + " 题包含未知问题代码：" + display(code));
      }
    }
  }

  private static String safeReason(Map<?, ?> item, String verdict) {
    String reason = string(item.get("safeReason"));
    if (reason.length() > 240) {
      reason = reason.substring(0, 240);
    }
    return display(verdict) + (reason.isBlank() ? "" : "（" + reason + "）");
  }

  private static Integer integer(Object value) {
    if (value instanceof Number number) {
      return number.intValue();
    }
    return null;
  }

  private static String normalized(Object value) {
    return string(value).toUpperCase(Locale.ROOT);
  }

  private static String string(Object value) {
    return value == null ? "" : String.valueOf(value).trim();
  }

  private static String display(String value) {
    return value.isBlank() ? "缺失" : value;
  }
}
