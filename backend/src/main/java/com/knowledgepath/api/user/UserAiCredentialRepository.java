package com.knowledgepath.api.user;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAiCredentialRepository extends JpaRepository<UserAiCredential, Long> {
  Optional<UserAiCredential> findByUserAndProvider(User user, String provider);

  List<UserAiCredential> findAllByUser(User user);
}
