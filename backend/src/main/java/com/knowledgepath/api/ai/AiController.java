package com.knowledgepath.api.ai;

import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AiController {
  private final AiGatewayService aiGatewayService;

  public AiController(AiGatewayService aiGatewayService) {
    this.aiGatewayService = aiGatewayService;
  }

  @PostMapping("/guidance")
  public ApiResponse<java.util.Map<String, Object>> guidance(
      Authentication authentication,
      @Valid @RequestBody AiDtos.GuidanceRequest request) {
    return ApiResponse.ok("ok", aiGatewayService.guidance(CurrentUser.from(authentication), request));
  }

  @PostMapping("/learning-paths")
  public ApiResponse<AiDtos.AiJobResponse> learningPath(
      Authentication authentication,
      @Valid @RequestBody AiDtos.LearningPathRequest request) {
    return ApiResponse.ok("job created", aiGatewayService.createLearningPath(CurrentUser.from(authentication), request));
  }

  @PostMapping("/quizzes")
  public ApiResponse<AiDtos.AiJobResponse> quiz(
      Authentication authentication,
      @Valid @RequestBody AiDtos.QuizRequest request) {
    return ApiResponse.ok("job created", aiGatewayService.createQuiz(CurrentUser.from(authentication), request));
  }

  @GetMapping("/jobs/{id}")
  public ApiResponse<AiDtos.AiJobResponse> job(Authentication authentication, @PathVariable String id) {
    return ApiResponse.ok(aiGatewayService.getJob(CurrentUser.from(authentication), id));
  }

  @PostMapping("/jobs/{id}/answers")
  public ApiResponse<AiDtos.AiJobResponse> answerClarification(
      Authentication authentication,
      @PathVariable String id,
      @Valid @RequestBody AiDtos.ClarificationAnswer request) {
    return ApiResponse.ok(
        "job resumed",
        aiGatewayService.answerClarification(CurrentUser.from(authentication), id, request));
  }

  @PostMapping("/jobs/{id}/cancel")
  public ApiResponse<AiDtos.AiJobResponse> cancelJob(
      Authentication authentication,
      @PathVariable String id) {
    return ApiResponse.ok(
        "job cancelled",
        aiGatewayService.cancelJob(CurrentUser.from(authentication), id));
  }
}
