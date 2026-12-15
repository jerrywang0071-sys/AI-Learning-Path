package com.knowledgepath.api.logging;

import com.fasterxml.jackson.databind.JsonNode;
import com.knowledgepath.api.ai.AiDtos;
import com.knowledgepath.api.conversation.ConversationDtos;
import com.knowledgepath.api.daily.DailyLearningDtos;
import com.knowledgepath.api.learning.LearningDtos;
import com.knowledgepath.api.mbti.MbtiDtos;
import com.knowledgepath.api.pet.PetDtos;
import com.knowledgepath.api.quiz.QuizDtos;
import com.knowledgepath.api.resource.ResourceDtos;
import com.knowledgepath.api.resource.VideoSummaryDtos;
import com.knowledgepath.api.user.UserDtos;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.web.multipart.MultipartHttpServletRequest;

/** Explicit projections only. Never serialize an HTTP body, arbitrary map, file, or exception. */
final class AuditFields {
  private static final Pattern UUID = Pattern.compile(
      "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
  private static final Set<String> PROVIDERS = Set.of(
      "openai", "deepseek", "zhipu", "moonshot", "doubao", "qwen", "gemini", "anthropic", "custom");

  // Error responses may contain text supplied by a user, a provider or a database.
  private static final Set<String> MESSAGES = Set.of(
      "ok", "created", "updated", "deleted", "registered", "logged in", "logged out", "refreshed",
      "credential saved", "app state saved", "message saved", "mbti saved", "attempt saved",
      "asset uploaded", "active asset updated", "job created", "job resumed", "job cancelled",
      "imported", "refresh queued", "feedback saved", "video summary generated",
      "Invalid request body", "Access denied", "Resource not found", "Method not allowed",
      "金币不足", "番茄钟尚未完成", "宠物状态已变化，请刷新后再试", "宠物没有生病",
      "请先完成前置任务和考核", "缺少本节点的合格测验记录", "请先提交成果并通过本节点的评阅");

  private AuditFields() {}

  static String message(String value) {
    return value != null && MESSAGES.contains(value) ? value : null;
  }

  static Map<String, Object> request(Object value, String route) {
    return switch (value) {
      case UserDtos.RegisterRequest r -> Map.of("credentials", "REDACTED");
      case UserDtos.LoginRequest r -> Map.of("credentials", "REDACTED");
      case UserDtos.RefreshRequest r -> Map.of("credentials", "REDACTED");
      case UserDtos.AiCredentialRequest r -> fields("provider", provider(r.provider()), "apiKey", "REDACTED");
      case UserDtos.AppStateRequest r -> fields("dailyGoal", r.dailyGoal(), "usesCustomApi", hasText(r.customApiBaseUrl()),
          "expectedRevision", r.expectedRevision(), "updateSequence", r.updateSequence());
      case UserDtos.AppStateNavigationRequest r -> fields("conversationId", r.currentConversationId(),
          "pathId", r.currentLearningPathId(), "expectedRevision", r.expectedRevision(), "updateSequence", r.updateSequence());
      case ConversationDtos.ConversationRequest r -> fields("learningPathId", r.learningPathId(),
          "topicLength", length(r.topic()), "titleLength", length(r.title()));
      case ConversationDtos.MessageRequest r -> fields("userMessage", r.userMessage(), "textLength", length(r.text()));
      case LearningDtos.LearningPathRequest r -> fields("sourceJobId", uuid(r.sourceJobId()));
      case LearningDtos.LearningPathUpdateRequest r -> fields("expectedRevision", r.expectedRevision(),
          "updateSequence", r.updateSequence(), "nodeCount", size(r.nodes()),
          "requestedCompleteCount", r.nodes() == null ? null : r.nodes().stream()
              .filter(n -> n != null && "completed".equals(n.status())).count());
      case DailyLearningDtos.PomodoroCommand r -> fields("action",
          choice(r.action(), "start", "pause", "reset", "configure", "finish"),
          "revision", r.revision(), "studyMinutes", r.studyMinutes(), "breakMinutes", r.breakMinutes());
      case MbtiDtos.MbtiRequest r -> Map.of("preference", "REDACTED");
      case PetDtos.ActiveAssetRequest r -> fields("assetId", uuid(r.assetId()), "reset", r.assetId() == null);
      case ResourceDtos.ResourceRequest r -> fields("type", resourceType(r.type()), "titleLength", length(r.title()));
      case ResourceDtos.RefreshRequest r -> fields("topicLength", length(r.topic()));
      case ResourceDtos.FeedbackRequest r -> fields("action", choice(r.action(), "click", "favorite", "complete"));
      case VideoSummaryDtos.SummaryRequest r -> fields("provider", provider(r.provider()), "usesTicket", hasText(r.ticket()));
      case AiDtos.LearningPathRequest r -> fields("provider", provider(r.provider()), "topicLength", length(r.topic()),
          "project", r.goal() != null);
      case AiDtos.QuizRequest r -> fields("pathId", r.pathId(), "nodeId", r.nodeId(),
          "batchRound", r.batchRound(), "provider", provider(r.provider()));
      case AiDtos.ClarificationAnswer r -> fields("answerLength", length(r.answer()));
      case AiDtos.GuidanceRequest r -> fields("action", choice(r.action(), "explore", "diagnose", "lesson", "remedy", "review"),
          "provider", provider(r.provider()), "hasImage", hasText(r.imageDataUrl()),
          "pathId", number(r.payload(), "pathId"), "nodeId", number(r.payload(), "nodeId"));
      case JsonNode json -> switch (route) {
        case "/api/pet/actions" -> fields("action", choice(json.path("action").textValue(), "food", "water", "cure", "pet", "touch"),
            "actionVersion", json.path("actionVersion").canConvertToLong() ? json.get("actionVersion").longValue() : null);
        case "/api/quizzes/attempts" -> fields("jobId", uuid(json.path("jobId").textValue()),
            "answerCount", json.path("answers").isArray() ? json.get("answers").size() : 0);
        case "/api/resources/personal" -> Map.of("usesTicket", json.hasNonNull("ticket"));
        default -> Map.of("body", "REDACTED");
      };
      default -> Map.of("body", "REDACTED");
    };
  }

  static Map<String, Object> upload(MultipartHttpServletRequest request) {
    var file = request.getFile("file");
    String mode = request.getParameter("visualMode");
    return fields("visualMode", mode == null ? "image" : choice(mode, "image", "petdex"),
        "sizeBytes", file == null ? null : file.getSize(),
        "contentType", file == null ? null : contentType(file.getContentType()));
  }

  static Map<String, Object> response(Object value) {
    return switch (value) {
      case null -> Map.of();
      case UserDtos.TokenResponse r -> fields("userId", r.user().id(), "role", choice(r.user().role(), "ADMIN", "USER"));
      case UserDtos.AiCredentialResponse r -> fields("credentialId", r.id(), "provider", provider(r.provider()));
      case UserDtos.AppStateResponse r -> fields("dailyGoal", r.dailyGoal(), "coins", r.coins(),
          "conversationId", r.currentConversationId(), "pathId", r.currentLearningPathId(),
          "revision", r.revision(), "updateSequence", r.updateSequence());
      case ConversationDtos.ConversationResponse r -> fields("conversationId", r.id(), "learningPathId", r.learningPathId(),
          "completedNodes", r.completedNodes(), "messageCount", size(r.messages()));
      case ConversationDtos.MessageResponse r -> fields("messageId", r.id(), "order", r.order(),
          "userMessage", r.userMessage(), "textLength", length(r.text()));
      case LearningDtos.LearningPathResponse r -> fields("pathId", r.id(), "progress", r.progress(),
          "nodeCount", size(r.nodes()), "completedNodes", r.nodes().stream().filter(n -> "completed".equals(n.status())).count(),
          "revision", r.revision(), "updateSequence", r.updateSequence());
      case DailyLearningDtos.DailyRecordResponse r -> fields("date", r.recordDate().toString(),
          "completedNodes", r.completedNodes(), "pomodoroCount", r.pomodoroCount(),
          "coinDelta", r.coinDelta(), "coins", r.coins(), "revision", r.pomodoro().revision(),
          "running", r.pomodoro().running(), "isBreak", r.pomodoro().isBreak(), "remainingSeconds", r.pomodoro().remainingSeconds());
      case QuizDtos.AttemptResponse r -> fields("attemptId", r.id(), "jobId", uuid(r.jobId()), "score", r.score(),
          "total", r.total(), "passed", r.passed());
      case MbtiDtos.MbtiResponse r -> fields("resultId", r.id());
      case PetDtos.PetStateResponse r -> fields("petId", r.id(), "hp", r.hp(), "hunger", r.hunger(),
          "thirst", r.thirst(), "mood", r.mood(), "experience", r.experience(), "sick", r.sick(),
          "dead", r.dead(), "actionVersion", r.actionVersion(), "coins", r.coins(), "assetId", uuid(r.activeAssetId()));
      case PetDtos.PetAssetResponse r -> fields("assetId", uuid(r.id()), "sizeBytes", r.sizeBytes(),
          "visualMode", choice(r.visualMode(), "image", "petdex"), "contentType", contentType(r.contentType()));
      case ResourceDtos.ResourceResponse r -> fields("resourceId", r.id(), "type", resourceType(r.type()), "verified", r.verified());
      case ResourceDtos.SearchItem r -> fields("resourceId", r.resource().id(), "type", resourceType(r.resource().type()),
          "resourceKey", r.resourceKey());
      case ResourceDtos.RefreshResponse r -> fields("status", choice(r.status(), "PENDING"));
      case VideoSummaryDtos.SummaryResponse r -> fields("summaryLength", length(r.summary()), "keyPoints", size(r.keyPoints()),
          "timestamps", size(r.timestamps()), "sanitized", r.sanitized());
      case Long count -> fields("feedbackCount", count);
      case AiDtos.AiJobResponse r -> fields("jobId", uuid(r.id()), "type", choice(r.type(), "learning_path", "quiz"),
          "status", r.status(), "phase", r.phase(), "progress", r.progress());
      case Map<?, ?> result -> fields("userCount", number(result, "userCount"),
          "passed", result.get("passed") instanceof Boolean b ? b : null,
          "checks", size(result.get("checks")), "routes", size(result.get("routes")),
          "questions", size(result.get("questions")), "hasExplanation", result.containsKey("explanation"));
      default -> Map.of("data", "REDACTED");
    };
  }

  static Map<String, Object> fields(Object... pairs) {
    var result = new LinkedHashMap<String, Object>();
    for (int i = 0; i < pairs.length; i += 2) {
      if (pairs[i + 1] != null) result.put((String) pairs[i], pairs[i + 1]);
    }
    return result;
  }

  static String uuid(String value) {
    return value != null && UUID.matcher(value).matches() ? value : null;
  }

  private static Object number(Map<?, ?> map, String key) {
    Object value = map == null ? null : map.get(key);
    return value instanceof Long || value instanceof Integer ? value : null;
  }

  private static Integer size(Object value) {
    return value instanceof Collection<?> list ? list.size() : null;
  }

  private static Integer length(String value) {
    return value == null ? null : value.length();
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }

  private static String choice(String value, String... permitted) {
    return value != null && List.of(permitted).contains(value) ? value : "OTHER";
  }

  private static String contentType(String type) {
    return choice(type, "image/png", "image/webp", "image/jpeg", "image/gif");
  }

  private static String resourceType(String type) {
    return choice(type, "article", "course", "video");
  }

  private static String provider(String value) {
    if (value == null || value.isBlank()) return "default";
    return PROVIDERS.contains(value) ? value : "OTHER";
  }
}
