package com.knowledgepath.api.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.security.core.userdetails.UserDetailsService;

public interface UserRepository extends JpaRepository<User, Long>, UserDetailsService {
  Optional<User> findByUsername(String username);

  boolean existsByUsername(String username);

  @Override
  default User loadUserByUsername(String username) {
    return findByUsername(username).orElseThrow(() -> new org.springframework.security.core.userdetails.UsernameNotFoundException(username));
  }
}
