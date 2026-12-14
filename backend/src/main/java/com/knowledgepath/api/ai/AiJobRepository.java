package com.knowledgepath.api.ai;

import com.knowledgepath.api.user.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiJobRepository extends JpaRepository<AiJob, String> {
  Optional<AiJob> findByIdAndUser(String id, User user);

  @EntityGraph(attributePaths = "user")
  Optional<AiJob> findWithUserById(String id);
}
