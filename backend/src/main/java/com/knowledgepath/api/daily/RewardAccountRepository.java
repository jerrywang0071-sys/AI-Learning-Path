package com.knowledgepath.api.daily;

import com.knowledgepath.api.user.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface RewardAccountRepository extends JpaRepository<RewardAccount, Long> {
  Optional<RewardAccount> findByUser(User user);
}
