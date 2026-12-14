package com.knowledgepath.api.learning;

import com.knowledgepath.api.user.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LearningPathRepository extends JpaRepository<LearningPath, Long> {
  List<LearningPath> findTop20ByUserOrderByUpdatedAtDesc(User user);

  Optional<LearningPath> findByIdAndUser(Long id, User user);

  Optional<LearningPath> findBySourceJobIdAndUser(String sourceJobId, User user);

  @org.springframework.data.jpa.repository.Query(
      "select count(n) from LearningNode n where n.path.user = ?1 and n.path.id = ?2 and n.status = 'completed'")
  int completedNodes(User user, Long pathId);

  boolean existsByIdAndUser(Long id, User user);
}
