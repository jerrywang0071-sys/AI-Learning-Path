package com.knowledgepath.api.resource;

import java.util.List;

public final class VideoSummaryDtos {
  private VideoSummaryDtos() {
  }

  public record SummaryRequest(
      String provider,
      String model,
      String customApiBaseUrl,
      String customApiModel,
      String ticket) {
  }

  public record Timestamp(String time, String text) {
  }

  public record SummaryResponse(
      String summary,
      List<String> keyPoints,
      List<Timestamp> timestamps,
      boolean sanitized) {
  }
}
