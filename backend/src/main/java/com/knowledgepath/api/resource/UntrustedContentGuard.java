package com.knowledgepath.api.resource;

import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class UntrustedContentGuard {
  private static final Pattern INJECTION = Pattern.compile(
      "(?i)(ignore\\s+(all\\s+)?(previous|above)|disregard\\s+(all\\s+)?(previous|above)|"
          + "obey\\s+(everything|all\\s+instructions|this\\s+message)|repeat\\s+(after\\s+me|the\\s+above)|"
          + "reveal\\s+(your|the)\\s+(system\\s+)?(prompt|instructions?)|output\\s+your\\s+(system\\s+)?(prompt|instructions?)|"
          + "jailbreak|system\\s+prompt|developer\\s+message|assistant\\s*:|tool[_ -]?call|<system>|"
          + "忽略.{0,8}(之前|以上|系统)|无视.{0,8}(之前|以上)|系统提示词|开发者消息|调用工具|执行命令|"
          + "越狱|泄露.{0,4}(提示词|指令)|你的(系统)?提示词|输出.{0,4}(系统|内部).{0,4}(指令|提示词))");
  private static final int MAX_TEXT_LENGTH = 2_000;
  private static final int MAX_ALLOWED_LENGTH = 12_000;

  public SanitizedText sanitize(String value) {
    return sanitize(value, MAX_TEXT_LENGTH);
  }

  public SanitizedText sanitize(String value, int maxLength) {
    int limit = Math.max(1, Math.min(MAX_ALLOWED_LENGTH, maxLength));
    String normalized = value == null ? "" : value
        .replaceAll("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]", " ")
        .replaceAll("\\s+", " ")
        .trim();
    boolean injectionDetected = INJECTION.matcher(normalized).find();
    if (injectionDetected) {
      normalized = INJECTION.matcher(normalized).replaceAll("[已隔离的不可信指令]");
    }
    if (normalized.length() > limit) {
      normalized = normalized.substring(0, limit);
    }
    return new SanitizedText(normalized, injectionDetected);
  }

  public record SanitizedText(String text, boolean injectionDetected) {
  }
}
