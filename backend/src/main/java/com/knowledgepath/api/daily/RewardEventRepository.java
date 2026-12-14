package com.knowledgepath.api.daily;

import com.knowledgepath.api.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

interface RewardEventRepository extends JpaRepository<RewardEvent, Long> {
  boolean existsByUserAndEventKey(User user, String eventKey);
}
