package com.knowledgepath.api.daily;

import com.knowledgepath.api.common.ApiResponse;
import com.knowledgepath.api.security.CurrentUser;
import com.knowledgepath.api.user.AppStateConflictException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/daily-records")
public class DailyLearningRecordController {
  private final DailyLearningRecordService service;
  private final RewardService rewards;

  public DailyLearningRecordController(DailyLearningRecordService service, RewardService rewards) {
    this.rewards = rewards;
    this.service = service;
  }

  @GetMapping("/today")
  public ApiResponse<DailyLearningDtos.DailyRecordResponse> today(Authentication authentication) {
    return ApiResponse.ok(rewards.today(CurrentUser.from(authentication)));
  }

  @GetMapping("/summary")
  public ApiResponse<DailyLearningDtos.DailySummaryResponse> summary(
      Authentication authentication,
      @RequestParam(defaultValue = "7") int days) {
    return ApiResponse.ok(service.summary(CurrentUser.from(authentication), days));
  }

  @PostMapping("/pomodoro")
  public ApiResponse<DailyLearningDtos.DailyRecordResponse> pomodoro(
      Authentication authentication,
      @Valid @RequestBody DailyLearningDtos.PomodoroCommand command) {
    return ApiResponse.ok(rewards.pomodoro(CurrentUser.from(authentication), command));
  }

  @ExceptionHandler(AppStateConflictException.class)
  public ResponseEntity<ApiResponse<Void>> timerConflict(AppStateConflictException error) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.fail(error.getMessage()));
  }
}
