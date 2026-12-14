package com.knowledgepath.api.daily;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class DailyLearningDtos {
  private DailyLearningDtos() {
  }

  public record PomodoroCommand(
      @NotBlank String action,
      @NotNull @Min(0) Long revision,
      @Min(1) @Max(600) Integer studyMinutes,
      @Min(1) @Max(120) Integer breakMinutes,
      @Null Integer coins,
      @Null Integer completedNodes,
      @Null Integer pomodoroCount,
      @Null Integer coinDelta,
      @Null Long remainingSeconds) {
  }

  public record PomodoroState(
      long revision, boolean running, boolean isBreak, int remainingSeconds,
      int studyMinutes, int breakMinutes, int sessions) {
  }

  public record DailyRecordResponse(
      LocalDate recordDate,
      int completedNodes,
      int pomodoroCount,
      int coinDelta,
      LocalDateTime updatedAt,
      int coins,
      PomodoroState pomodoro) {
  }

  public record DailySummaryDay(
      LocalDate recordDate,
      int completedNodes,
      int pomodoroCount,
      int coinDelta,
      boolean active) {
  }

  public record DailySummaryResponse(
      int days,
      long totalCompletedNodes,
      long totalPomodoroCount,
      long totalCoinDelta,
      int streakDays,
      List<DailySummaryDay> records) {
  }
}
