package com.knowledgepath.api.quality;

import java.util.regex.Pattern;

/** Matches explicit course labels. Shared concepts and cross-course comparisons remain ambiguous. */
public enum MathCourseScope {
  HIGHER("高等数学", "高等数学|(?:大学|本科)\\s*微积分|(?<![提最较更升偏])高数(?![学字位量值据])"),
  HIGH_SCHOOL("高中数学", "高中(?:阶段)?\\s*(?:数学|函数|导数|极限)|"
      + "高[一二三]\\s*(?:(?:上|下)册\\s*)?(?:数学|函数|导数)|高考\\s*(?:数学|函数|导数)");

  private static final Pattern SCHOOL_PREREQUISITE =
      Pattern.compile("高中(?:数学|函数)(?:的)?(?:直观|已有)?基础(?:之)?上");
  private static final Pattern SCHOOL_STAGE = Pattern.compile(
      "高中\\s*(?:阶段|课程|教材|必修)|高[一二三]\\s*(?:必修|教材)|高考\\s*(?:复习|真题|题型)");

  private final String label;
  private final Pattern marker;

  MathCourseScope(String label, String marker) {
    this.label = label;
    this.marker = Pattern.compile(marker);
  }

  public String label() {
    return label;
  }

  public static MathCourseScope explicitIn(String text) {
    return explicitIn(text, null);
  }

  public static MathCourseScope explicitIn(String topic, String confirmedScope) {
    String text = withoutPrerequisite(topic);
    boolean higher = HIGHER.marker.matcher(text).find();
    boolean school = HIGH_SCHOOL.marker.matcher(text).find();
    if (!higher && !school && confirmedScope != null) {
      return explicitIn(confirmedScope);
    }
    return singleCourse(higher, school);
  }

  public boolean conflictsWith(String text) {
    MathCourseScope scope = explicitIn(text);
    return scope != null && scope != this;
  }

  public boolean conflictsWith(String title, String description) {
    MathCourseScope headline = candidateCourse(title);
    if (headline != null) {
      return headline != this;
    }
    MathCourseScope detail = candidateCourse(description);
    return detail != null && detail != this;
  }

  private static MathCourseScope candidateCourse(String value) {
    String text = withoutPrerequisite(value);
    return singleCourse(HIGHER.marker.matcher(text).find(),
        HIGH_SCHOOL.marker.matcher(text).find() || SCHOOL_STAGE.matcher(text).find());
  }

  private static String withoutPrerequisite(String text) {
    return text == null ? "" : SCHOOL_PREREQUISITE.matcher(text).replaceAll("");
  }

  private static MathCourseScope singleCourse(boolean higher, boolean school) {
    return higher == school ? null : higher ? HIGHER : HIGH_SCHOOL;
  }
}
