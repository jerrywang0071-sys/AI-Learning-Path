package com.knowledgepath.api.mbti;

import com.knowledgepath.api.user.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MbtiResultRepository extends JpaRepository<MbtiResult, Long> {
  Optional<MbtiResult> findTopByUserOrderByCreatedAtDesc(User user);
}
