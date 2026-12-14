package com.knowledgepath.api.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAppStateRepository extends JpaRepository<UserAppState, Long> {
  Optional<UserAppState> findByUser(User user);
}
