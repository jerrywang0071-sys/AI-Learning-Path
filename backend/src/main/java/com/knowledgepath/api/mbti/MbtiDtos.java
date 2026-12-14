package com.knowledgepath.api.mbti;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.util.Map;

public final class MbtiDtos {
  private MbtiDtos() {
  }

  public record MbtiRequest(@NotBlank @jakarta.validation.constraints.Pattern(regexp = "[EI][NS][TF][JP]") String type,
      @NotBlank @jakarta.validation.constraints.Size(max = 20) String mode,
      @jakarta.validation.constraints.Size(max = 0, message = "此接口仅保存自选偏好") Map<String, Integer> scores) {
  }

  public record MbtiResponse(Long id, String type, String mode, Object scores, LocalDateTime createdAt) {
  }
}
