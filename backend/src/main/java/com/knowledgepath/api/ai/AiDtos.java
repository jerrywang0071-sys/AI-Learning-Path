package com.knowledgepath.api.ai;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class AiDtos {
  private AiDtos() {
  }

  public record LearningPathRequest(
      @NotBlank @jakarta.validation.constraints.Size(max = 160) String topic,
      @jakarta.validation.constraints.Pattern(regexp = "[EI][NS][TF][JP]") String mbtiType,
      String provider,
      String model,
      String customApiBaseUrl,
      String customApiModel,
      ScopeProfile scopeProfile,
      Map<String, Object> goal) {
  }

  public record GuidanceRequest(
      @NotBlank String action,
      @jakarta.validation.constraints.NotEmpty Map<String, Object> payload,
      String imageDataUrl,
      String provider,
      String model,
      String customApiBaseUrl,
      String customApiModel) {
  }

  public record QuizRequest(
      @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Positive Long pathId,
      @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Positive Long nodeId,
      String provider,
      String model,
      String customApiBaseUrl,
      String customApiModel,
      @jakarta.validation.constraints.PositiveOrZero Integer batchRound) {
  }

  public record ScopeProfile(String domain, String software, String version, String scope) {
  }

  public record Clarification(String field, String question, List<String> options) {
  }

  public record ClarificationAnswer(@NotBlank String answer) {
  }

  public record AiJobResponse(
      String id,
      String type,
      AiJobStatus status,
      String provider,
      String model,
      Object result,
      String errorMessage,
      LocalDateTime createdAt,
      LocalDateTime updatedAt,
      AiJobPhase phase,
      int progress,
      String safeSummary,
      Object partialResult,
      Object clarification,
      ScopeProfile scopeProfile) {
    public static AiJobResponse from(
        AiJob job,
        Object result,
        Object partialResult,
        Object clarification,
        ScopeProfile scopeProfile) {
      return new AiJobResponse(
          job.getId(),
          job.getType(),
          job.getStatus(),
          job.getProvider(),
          job.getModel(),
          result,
          "quiz".equals(job.getType()) && job.getErrorMessage() != null
              ? "测验生成未完成，请检查模型设置后重试。" : job.getErrorMessage(),
          job.getCreatedAt(),
          job.getUpdatedAt(),
          job.getPhase(),
          job.getProgress(),
          job.getSafeSummary(),
          partialResult,
          clarification,
          scopeProfile);
    }
  }
}
