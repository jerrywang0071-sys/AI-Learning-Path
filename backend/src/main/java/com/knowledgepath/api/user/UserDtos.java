package com.knowledgepath.api.user;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Null;
import java.time.LocalDateTime;
import java.util.List;

public final class UserDtos {
  private UserDtos() {
  }

  public record RegisterRequest(
      @NotBlank @Size(min = 3, max = 64) String username,
      @NotBlank @Size(min = 6, max = 128) String password,
      @NotBlank @Size(max = 64) String nickname) {
  }

  public record LoginRequest(@NotBlank String username, @NotBlank String password) {
  }

  public record RefreshRequest(@NotBlank String refreshToken) {
  }

  public record TokenResponse(String accessToken, String refreshToken, UserProfile user) {
  }

  public record UserProfile(Long id, String username, String nickname, String role, LocalDateTime createdAt) {
    public static UserProfile from(User user) {
      return new UserProfile(user.getId(), user.getUsername(), user.getNickname(), user.getRole().name(), user.getCreatedAt());
    }
  }

  public record AiCredentialRequest(@NotBlank String provider, @NotBlank @Size(min = 8, max = 4096) String apiKey,
      @Size(max = 512) String customApiBaseUrl) {
  }

  public record AiCredentialResponse(Long id, String provider, String keyPreview) {
    public static AiCredentialResponse from(UserAiCredential credential) {
      return new AiCredentialResponse(credential.getId(), credential.getProvider(), "configured");
    }
  }

  public record AiCredentialList(List<AiCredentialResponse> credentials) {
  }

  public record AppStateRequest(
      @Size(max = 128) String selectedModel,
      @Size(max = 512) String customApiBaseUrl,
      @Size(max = 128) String customApiModel,
      @jakarta.validation.constraints.Pattern(regexp = "[EI][NS][TF][JP]") String mbtiType,
      @Min(1) @Max(10) int dailyGoal,
      @Null Integer coins,
      @Null Long currentConversationId,
      @Null Long currentLearningPathId,
      @Null Object activeLearningPath,
      @Min(0) Long expectedRevision,
      @Min(1) Long updateSequence) {
  }

  public record AppStateNavigationRequest(
      Long currentConversationId,
      Long currentLearningPathId,
      @Min(0) Long expectedRevision,
      @Min(1) Long updateSequence) {
  }

  public record AppStateResponse(
      String selectedModel,
      String customApiBaseUrl,
      String customApiModel,
      String mbtiType,
      int dailyGoal,
      int coins,
      Long currentConversationId,
      Long currentLearningPathId,
      JsonNode activeLearningPath,
      LocalDateTime updatedAt,
      long revision,
      long updateSequence) {
    public AppStateResponse(
        String selectedModel,
        String customApiBaseUrl,
        String customApiModel,
        String mbtiType,
        int dailyGoal,
        int coins,
        Long currentConversationId,
        Long currentLearningPathId,
        JsonNode activeLearningPath,
        LocalDateTime updatedAt) {
      this(selectedModel, customApiBaseUrl, customApiModel, mbtiType, dailyGoal, coins,
          currentConversationId, currentLearningPathId, activeLearningPath, updatedAt, 0, 0);
    }
  }
}
