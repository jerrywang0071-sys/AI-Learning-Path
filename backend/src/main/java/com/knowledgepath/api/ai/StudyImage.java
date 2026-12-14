package com.knowledgepath.api.ai;

import com.knowledgepath.api.common.BadRequestException;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** Inline attachments only. The server never fetches or stores a user-supplied URL. */
record StudyImage(String mime, String base64) {
  private static final int MAX_BYTES = 2 * 1024 * 1024;
  private static final byte[] PNG = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
  private static final byte[] JPEG = {(byte) 255, (byte) 216, (byte) 255};

  static StudyImage read(String url, String action) {
    if (url == null || url.isEmpty()) return null;
    if (!(action.equals("review") || action.equals("remedy")) || url.length() > 2800000) throw invalid();
    String mime = url.startsWith("data:image/png;base64,") ? "image/png" : "image/jpeg";
    if (!url.startsWith("data:" + mime + ";base64,")) throw invalid();
    String data = url.substring(url.indexOf(',') + 1);
    byte[] bytes;
    try {
      bytes = Base64.getDecoder().decode(data);
    } catch (IllegalArgumentException error) {
      throw invalid();
    }
    byte[] signature = mime.equals("image/png") ? PNG : JPEG;
    if (bytes.length > MAX_BYTES || bytes.length < 16 ||
        !Arrays.equals(bytes, 0, signature.length, signature, 0, signature.length)) throw invalid();
    return new StudyImage(mime, data);
  }

  private static BadRequestException invalid() {
    return new BadRequestException("请提交一张不超过 2 MB 的 PNG 或 JPEG 图片");
  }

  Object userContent(String provider, String prompt) {
    var text = Map.of("type", "text", "text", prompt);
    return switch (provider) {
      case "gemini" -> List.of(Map.of("text", prompt),
          Map.of("inlineData", Map.of("mimeType", mime, "data", base64)));
      case "anthropic" -> List.of(Map.of("type", "image",
          "source", Map.of("type", "base64", "media_type", mime, "data", base64)), text);
      default -> List.of(text, Map.of("type", "image_url",
          "image_url", Map.of("url", "data:" + mime + ";base64," + base64)));
    };
  }
}
