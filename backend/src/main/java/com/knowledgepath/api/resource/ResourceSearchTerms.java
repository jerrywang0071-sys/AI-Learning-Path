package com.knowledgepath.api.resource;

import com.knowledgepath.api.quality.MathCourseScope;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shorter retrieval queries are alternatives only. Verification always receives the original scope. */
final class ResourceSearchTerms {
  private static final Pattern FLY_BUCK = Pattern.compile(
      "(?i)(?<![a-z0-9])(?:fly[\\s\\p{Pd}]*buck|isolated[\\s\\p{Pd}]+buck)(?![a-z0-9])"
          + "|隔离式?降压");
  private static final Pattern NON_ISOLATED = Pattern.compile(
      "(?i)non[\\s\\p{Pd}]*isolated[\\s\\p{Pd}]+buck|非隔离式?降压");
  private static final Pattern TERM = Pattern.compile(
      "(?<![a-zA-Z0-9])(?:[a-zA-Z][a-zA-Z0-9]*(?:[\\p{Pd}./][a-zA-Z0-9]+)+|[A-Z]{2,}[0-9]*)(?![a-zA-Z0-9])");

  private ResourceSearchTerms() {}

  static boolean flyBuck(String text) {
    return text != null && FLY_BUCK.matcher(NON_ISOLATED.matcher(text).replaceAll(" ")).find();
  }

  static List<String> keywords(String query, Set<String> tokenVariants, boolean chinese) {
    if (flyBuck(query)) {
      return chinese ? List.of("Fly-Buck", "Flybuck", "隔离式降压", "isolated buck")
          : List.of("Fly-Buck converter", "Flybuck", "isolated buck converter");
    }
    // Long generated titles, e.g. "CAN-FD 的仲裁机制", rarely occur verbatim in a video title.
    // Keep hyphenated terms intact and try the raw phrase without forcing 教程/tutorial.
    Set<String> queries = new LinkedHashSet<>();
    queries.add(query);
    MathCourseScope course = MathCourseScope.explicitIn(query);
    if (course == null) {
      Matcher matcher = TERM.matcher(query);
      if (matcher.find()) {
        queries.add(matcher.group());
      }
    }
    for (String variant : tokenVariants) {
      String scoped = course != null && MathCourseScope.explicitIn(variant) == null
          ? course.label() + " " + variant : variant;
      queries.add(scoped + (chinese ? " 教程" : " tutorial"));
    }
    return queries.stream().limit(5).toList();
  }
}
