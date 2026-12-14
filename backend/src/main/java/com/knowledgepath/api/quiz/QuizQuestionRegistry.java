package com.knowledgepath.api.quiz;

import com.knowledgepath.api.user.User;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 已出题登记：为每道题生成稳定 ID 与规范化指纹，供追加练习去重。
 * 指纹只依赖“题干 + 选项内容”（选项排序后参与计算），因此同一道题无论选项顺序如何变化都能识别。
 */
@Service
public class QuizQuestionRegistry {
  private static final Logger log = LoggerFactory.getLogger(QuizQuestionRegistry.class);
  private static final Pattern NON_SIGNIFICANT = Pattern.compile("[^\\p{L}\\p{N}%.#+*/=<>≤≥≈≠∫∑∏∞√∂∇→←↔∈∉⊂⊆∪∩@]");

  private final QuizQuestionLogRepository repository;

  public QuizQuestionRegistry(QuizQuestionLogRepository repository) {
    this.repository = repository;
  }

  /** 规范化文本：小写、去空白与标点，保留字母数字与常用数学符号。 */
  public String normalize(String value) {
    if (value == null) {
      return "";
    }
    return NON_SIGNIFICANT.matcher(value.toLowerCase(Locale.ROOT)).replaceAll("");
  }

  /** 题干与选项排序后一起参与指纹，避免选项顺序变化导致漏判重复。 */
  public String fingerprintOf(Map<String, Object> question) {
    if (question == null) {
      return "";
    }
    String questionText = normalize(String.valueOf(question.get("question")));
    List<String> options = new ArrayList<>();
    Object rawOptions = question.get("options");
    if (rawOptions instanceof List<?> list) {
      for (Object option : list) {
        options.add(normalize(String.valueOf(option)));
      }
    }
    options.sort(Comparator.naturalOrder());
    String fingerprint = sha256(questionText + "|" + String.join("|", options));
    return fingerprint;
  }

  /** 仅供出题提示词使用，客户端不获得题目元数据。 */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> issuedSummary(User user) {
    return repository.findTop60ByUserOrderByCreatedAtDesc(user).stream()
        .map(this::toSummary)
        .toList();
  }

  /** 返回本批与已登记题目冲突的题目（按题干文本）。 */
  @Transactional(readOnly = true)
  public List<String> conflicts(User user, List<Map<String, Object>> quiz) {
    List<String> conflicts = new ArrayList<>();
    Set<String> seenInBatch = new HashSet<>();
    if (quiz == null) {
      return conflicts;
    }
    for (Map<String, Object> question : quiz) {
      String fingerprint = fingerprintOf(question);
      if (fingerprint.isBlank()) {
        continue;
      }
      if (!seenInBatch.add(fingerprint)) {
        conflicts.add(String.valueOf(question.get("question")));
      } else if (repository.existsByUserAndFingerprint(user, fingerprint)) {
        conflicts.add(String.valueOf(question.get("question")));
      }
    }
    return conflicts;
  }

  /** 登记一批已通过校验的题目；重复指纹自动跳过，保持幂等。 */
  @Transactional
  public void register(User user, String nodeTitle, int round, List<Map<String, Object>> quiz) {
    if (quiz == null || user == null) {
      return;
    }
    int inserted = 0;
    for (Map<String, Object> question : quiz) {
      String fingerprint = fingerprintOf(question);
      if (fingerprint.isBlank() || repository.existsByUserAndFingerprint(user, fingerprint)) {
        continue;
      }
      repository.save(new QuizQuestionLog(
          user,
          fingerprint.substring(0, 16),
          fingerprint,
          nodeTitle,
          trimTo(String.valueOf(question.get("question")), 500),
          trimTo(String.valueOf(question.get("knowledgePoint")), 120),
          question.get("answer") instanceof Number number ? number.intValue() : null,
          round));
      inserted += 1;
    }
    if (inserted > 0) {
      log.info("registered {} quiz questions for user {} (round {})", inserted, user.getId(), round);
    }
  }

  private Map<String, Object> toSummary(QuizQuestionLog entry) {
    Map<String, Object> summary = new LinkedHashMap<>();
    // 兼容旧记录，避免使用模型指定的自由文本 ID。
    summary.put("questionId", entry.getFingerprint().substring(0, 16));
    summary.put("fingerprint", entry.getFingerprint());
    summary.put("question", entry.getQuestion());
    summary.put("knowledgePoint", entry.getKnowledgePoint());
    summary.put("nodeTitle", entry.getNodeTitle());
    summary.put("round", entry.getRound());
    summary.put("createdAt", entry.getCreatedAt());
    return summary;
  }

  private String sha256(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder(bytes.length * 2);
      for (byte b : bytes) {
        hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
      }
      return hex.toString();
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 unavailable", exception);
    }
  }

  private String trimTo(String value, int maxLength) {
    if (value == null) {
      return "";
    }
    String trimmed = value.trim();
    return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
  }
}
