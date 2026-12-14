package com.knowledgepath.api.security;

import com.knowledgepath.api.user.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AuthSessionRepository extends JpaRepository<AuthSession, String> {
  @Query("select s.user from AuthSession s where s.id = ?1 and s.user.id = ?2 and s.expiresAt > ?3")
  Optional<User> activeUser(String sessionId, Long userId, long now);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from AuthSession s where s.id = ?1 and s.user.id = ?2")
  Optional<AuthSession> lockSession(String sessionId, Long userId);

  @Modifying
  @Query("delete from AuthSession s where s.id = ?1 and s.user.id = ?2")
  void revoke(String sessionId, Long userId);

  @Modifying
  @Query("delete from AuthSession s where s.user.id = ?1 and s.expiresAt <= ?2")
  void purgeExpired(Long userId, long now);
}
