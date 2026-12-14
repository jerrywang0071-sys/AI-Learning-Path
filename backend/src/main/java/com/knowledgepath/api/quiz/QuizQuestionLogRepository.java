package com.knowledgepath.api.quiz;

import com.knowledgepath.api.user.User;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizQuestionLogRepository extends JpaRepository<QuizQuestionLog, Long> {
  List<QuizQuestionLog> findTop60ByUserOrderByCreatedAtDesc(User user);

  boolean existsByUserAndFingerprint(User user, String fingerprint);
}
