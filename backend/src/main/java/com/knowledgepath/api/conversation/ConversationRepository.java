package com.knowledgepath.api.conversation;

import com.knowledgepath.api.user.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
  List<Conversation> findTop20ByUserOrderByUpdatedAtDesc(User user);

  Optional<Conversation> findByIdAndUser(Long id, User user);

  boolean existsByIdAndUser(Long id, User user);
}
