package com.knowledgepath.api.learning;

import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/learning-paths")
public class LearningPathController {
  private final LearningPathService service;

  public LearningPathController(LearningPathService service) {
    this.service = service;
  }

  @GetMapping
  public ApiResponse<List<LearningDtos.LearningPathResponse>> list(Authentication authentication) {
    return ApiResponse.ok(service.list(CurrentUser.from(authentication)));
  }

  @PostMapping
  public ApiResponse<LearningDtos.LearningPathResponse> create(
      Authentication authentication,
      @Valid @RequestBody LearningDtos.LearningPathRequest request) {
    return ApiResponse.ok("created", service.create(CurrentUser.from(authentication), request));
  }

  @GetMapping("/{id}")
  public ApiResponse<LearningDtos.LearningPathResponse> get(Authentication authentication, @PathVariable Long id) {
    return ApiResponse.ok(service.get(CurrentUser.from(authentication), id));
  }

  @PutMapping("/{id}")
  public ApiResponse<LearningDtos.LearningPathResponse> update(
      Authentication authentication,
      @PathVariable Long id,
      @Valid @RequestBody LearningDtos.LearningPathUpdateRequest request) {
    return ApiResponse.ok("updated", service.update(CurrentUser.from(authentication), id, request));
  }

  @ExceptionHandler(LearningPathConflictException.class)
  public ResponseEntity<ApiResponse<Void>> conflict(LearningPathConflictException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.fail(exception.getMessage()));
  }
}
