package com.knowledgepath.api.ai;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.quality.MathCourseScope;
import java.util.List;
import org.springframework.stereotype.Component;

/** Validates model-produced scope definitions without embedding a catalogue of domains or tools. */
@Component
public class ScopeProfileResolver {
  static final String MODEL_PENDING = "待模型识别";

  public Resolution resolve(String topic, AiDtos.ScopeProfile requested) {
    if (isComplete(requested) && !requiresModel(requested)) {
      return new Resolution(preserveExplicitCourse(topic, normalize(requested, topic)), null);
    }
    return new Resolution(
        new AiDtos.ScopeProfile(MODEL_PENDING, MODEL_PENDING, MODEL_PENDING, clean(topic)),
        null);
  }

  public Resolution validateModelResolution(
      String topic,
      AiDtos.ScopeProfile profile,
      AiDtos.Clarification clarification) {
    AiDtos.ScopeProfile normalized = normalize(profile, topic);
    if (!isComplete(normalized)) {
      throw new BadRequestException("AI 范围识别结果缺少 domain、software、version 或 scope");
    }
    if (clarification != null) {
      validateClarification(clarification);
      MathCourseScope course = MathCourseScope.explicitIn(topic);
      if (course != null && clarification.options().stream().anyMatch(course::conflictsWith)) {
        clarification = null;
      }
    }
    return new Resolution(preserveExplicitCourse(topic, normalized), clarification);
  }

  public AiDtos.ScopeProfile validateAnsweredProfile(String topic, AiDtos.ScopeProfile profile) {
    AiDtos.ScopeProfile normalized = normalize(profile, topic);
    if (!isComplete(normalized) || MODEL_PENDING.equals(normalized.domain())) {
      throw new BadRequestException("AI 未能根据澄清答案锁定学习范围");
    }
    return preserveExplicitCourse(topic, normalized);
  }

  /**
   * Compatibility entry point for old callers. Dynamic clarification answers must be resolved by
   * the model; this method intentionally fails closed instead of consulting a static option map.
   */
  @Deprecated
  public AiDtos.ScopeProfile answer(
      AiDtos.ScopeProfile current,
      AiDtos.Clarification clarification,
      String answer) {
    throw new BadRequestException("范围澄清必须由 AI 模型动态解析");
  }

  public boolean requiresModel(AiDtos.ScopeProfile profile) {
    return profile == null || MODEL_PENDING.equals(clean(profile.domain()));
  }

  private void validateClarification(AiDtos.Clarification clarification) {
    if (clean(clarification.field()).isBlank() || clean(clarification.question()).isBlank()) {
      throw new BadRequestException("AI 范围澄清问题缺少字段或问题文本");
    }
    List<String> options = clarification.options();
    if (options == null || options.size() < 2 || options.size() > 4
        || options.stream().map(ScopeProfileResolver::clean).anyMatch(String::isBlank)
        || options.stream().map(ScopeProfileResolver::clean).distinct().count() != options.size()) {
      throw new BadRequestException("AI 范围澄清选项必须包含 2 到 4 个互不重复的非空选项");
    }
  }

  private boolean isComplete(AiDtos.ScopeProfile profile) {
    return profile != null
        && !clean(profile.domain()).isBlank()
        && !clean(profile.software()).isBlank()
        && !clean(profile.version()).isBlank()
        && !clean(profile.scope()).isBlank();
  }

  private AiDtos.ScopeProfile preserveExplicitCourse(String topic, AiDtos.ScopeProfile profile) {
    MathCourseScope course = MathCourseScope.explicitIn(topic);
    if (course == null) {
      return profile;
    }
    if (course.conflictsWith(profile.domain()) || course.conflictsWith(profile.scope())) {
      return new AiDtos.ScopeProfile(course.label(), profile.software(), profile.version(), clean(topic));
    }
    if (MathCourseScope.explicitIn(profile.domain()) == course) {
      return profile;
    }
    return new AiDtos.ScopeProfile(course.label(), profile.software(), profile.version(), profile.scope());
  }

  private AiDtos.ScopeProfile normalize(AiDtos.ScopeProfile profile, String topic) {
    if (profile == null) {
      return null;
    }
    return new AiDtos.ScopeProfile(
        clean(profile.domain()),
        clean(profile.software()),
        clean(profile.version()),
        clean(profile.scope()).isBlank() ? clean(topic) : clean(profile.scope()));
  }

  private static String clean(String value) {
    return value == null ? "" : value.trim().replaceAll("\\s+", " ");
  }

  public record Resolution(AiDtos.ScopeProfile profile, AiDtos.Clarification clarification) {
    public boolean needsInput() {
      return clarification != null;
    }
  }
}
