package com.knowledgepath.api.pet;

import com.knowledgepath.api.user.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface PetStateRepository extends JpaRepository<PetState, Long> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<PetState> findByUser(User user);
}
