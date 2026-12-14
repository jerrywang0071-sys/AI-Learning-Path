package com.knowledgepath.api.learning;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class LearningDtos {
  private LearningDtos() {
  }

  public record LearningPathRequest(@NotBlank @Size(max = 36) String sourceJobId) {
  }

  public record LearningNodeRequest(
      int order,
      @NotBlank @Size(max = 180) String title,
      String description,
      List<Map<String, Object>> resources,
      List<Integer> viewedResources,
      String status,
      Long id,
      Map<String, Object> task,
      Map<String, Object> study,
      String resourceWarning) {
  }

  public record LearningPathUpdateRequest(
      String title,
      String description,
      @jakarta.validation.constraints.Null(message = "进度由服务端计算") Integer progress,
      Map<String, Object> scopeProfile,
      @Valid List<LearningNodeRequest> nodes,
      @Min(0) Long expectedRevision,
      @Min(1) Long updateSequence,
      Map<String, Object> goal) {
  }

  public record LearningPathResponse(
      Long id,
      String topic,
      String title,
      String description,
      String mbtiType,
      Object scopeProfile,
      int progress,
      List<LearningNodeResponse> nodes,
      LocalDateTime createdAt,
      long revision,
      long updateSequence,
      Object goal) {
    public LearningPathResponse(
        Long id,
        String topic,
        String title,
        String description,
        String mbtiType,
        int progress,
        List<LearningNodeResponse> nodes,
        LocalDateTime createdAt) {
      this(id, topic, title, description, mbtiType, null, progress, nodes, createdAt, 0, 0, null);
    }
  }

  public record LearningNodeResponse(
      Long id,
      int order,
      String title,
      String description,
      Object resources,
      Object viewedResources,
      String status,
      Object task,
      Object study,
      String resourceWarning) {
  }
}
