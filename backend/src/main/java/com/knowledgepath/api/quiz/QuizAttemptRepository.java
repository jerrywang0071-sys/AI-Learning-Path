package com.knowledgepath.api.quiz;

import com.knowledgepath.api.user.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {
  Optional<QuizAttempt> findByJobIdAndUser(String jobId, User user);

  boolean existsByUserAndPathIdAndNodeIdAndJobIdAndPassedTrue(User user, Long pathId, Long nodeId, String jobId);

  List<QuizAttempt> findTop30ByUserOrderByCreatedAtDesc(User user);
}
