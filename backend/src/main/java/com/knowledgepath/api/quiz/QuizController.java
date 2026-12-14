package com.knowledgepath.api.quiz;

import com.fasterxml.jackson.databind.JsonNode;
import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.security.CurrentUser;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/quizzes")
public class QuizController {
  private final QuizService service;
  private final QuizQuestionRegistry questionRegistry;

  public QuizController(QuizService service, QuizQuestionRegistry questionRegistry) {
    this.service = service;
    this.questionRegistry = questionRegistry;
  }

  @PostMapping("/attempts")
  public ApiResponse<QuizDtos.AttemptResponse> save(
      Authentication authentication,
      @RequestBody JsonNode request) {
    return ApiResponse.ok("attempt saved", service.save(CurrentUser.from(authentication), QuizDtos.AttemptRequest.parse(request)));
  }

  @GetMapping("/history")
  public ApiResponse<List<QuizDtos.AttemptResponse>> history(Authentication authentication) {
    return ApiResponse.ok(service.history(CurrentUser.from(authentication)));
  }

  @GetMapping("/issued")
  public ApiResponse<List<Map<String, Object>>> issued(Authentication authentication) {
    return ApiResponse.ok(questionRegistry.issuedSummary(CurrentUser.from(authentication)).stream()
        .map(item -> Map.of("questionId", item.get("questionId"), "fingerprint", item.get("fingerprint")))
        .toList());
  }
}
