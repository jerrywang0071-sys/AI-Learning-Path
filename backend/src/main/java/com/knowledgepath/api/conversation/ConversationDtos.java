package com.knowledgepath.api.conversation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class ConversationDtos {
  private ConversationDtos() {
  }

  public record ConversationRequest(
      @Size(max = 120) String topic,
      @Size(max = 160) String title,
      Long learningPathId,
      @jakarta.validation.constraints.Null(message = "完成数由服务端计算") Integer completedNodes,
      @jakarta.validation.constraints.Null(message = "余额由服务端计算") Integer coins) {
  }

  public record MessageRequest(@NotBlank @Size(max = 20000) String text, boolean userMessage) {
  }

  public record ConversationResponse(
      Long id,
      String topic,
      String title,
      Long learningPathId,
      int completedNodes,
      List<MessageResponse> messages,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
  }

  public record MessageResponse(Long id, int order, String text, boolean userMessage, LocalDateTime createdAt) {
  }
}
