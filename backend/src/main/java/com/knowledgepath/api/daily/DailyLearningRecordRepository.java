package com.knowledgepath.api.daily;

import com.knowledgepath.api.user.User;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyLearningRecordRepository extends JpaRepository<DailyLearningRecord, Long> {
  Optional<DailyLearningRecord> findByUserAndRecordDate(User user, LocalDate recordDate);

  List<DailyLearningRecord> findByUserAndRecordDateBetweenOrderByRecordDateAsc(User user, LocalDate startDate, LocalDate endDate);
}
