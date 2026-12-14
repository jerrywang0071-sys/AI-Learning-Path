package com.knowledgepath.api.daily;

import com.knowledgepath.api.user.User;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DailyLearningRecordService {
  private final DailyLearningRecordRepository repository;

  public DailyLearningRecordService(DailyLearningRecordRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true)
  public DailyLearningDtos.DailySummaryResponse summary(User user, int requestedDays) {
    int days = Math.max(1, Math.min(30, requestedDays));
    LocalDate endDate = LocalDate.now();
    LocalDate startDate = endDate.minusDays(days - 1L);
    Map<LocalDate, DailyLearningRecord> recordsByDate = new LinkedHashMap<>();
    repository.findByUserAndRecordDateBetweenOrderByRecordDateAsc(user, startDate, endDate)
        .forEach(record -> recordsByDate.put(record.getRecordDate(), record));

    long totalCompletedNodes = 0;
    long totalPomodoroCount = 0;
    long totalCoinDelta = 0;
    int streakDays = 0;
    boolean streakOpen = true;
    List<DailyLearningDtos.DailySummaryDay> summaryDays = new ArrayList<>();
    for (int offset = 0; offset < days; offset += 1) {
      LocalDate date = startDate.plusDays(offset);
      DailyLearningRecord record = recordsByDate.get(date);
      int completedNodes = record == null ? 0 : record.getCompletedNodes();
      int pomodoroCount = record == null ? 0 : record.getPomodoroCount();
      int coinDelta = record == null ? 0 : record.getCoinDelta();
      boolean active = completedNodes > 0 || pomodoroCount > 0;
      totalCompletedNodes += completedNodes;
      totalPomodoroCount += pomodoroCount;
      totalCoinDelta += coinDelta;
      summaryDays.add(new DailyLearningDtos.DailySummaryDay(date, completedNodes, pomodoroCount, coinDelta, active));
    }

    for (int index = summaryDays.size() - 1; index >= 0 && streakOpen; index -= 1) {
      if (summaryDays.get(index).active()) {
        streakDays += 1;
      } else {
        streakOpen = false;
      }
    }

    return new DailyLearningDtos.DailySummaryResponse(
        days,
        totalCompletedNodes,
        totalPomodoroCount,
        totalCoinDelta,
        streakDays,
        summaryDays);
  }
}
