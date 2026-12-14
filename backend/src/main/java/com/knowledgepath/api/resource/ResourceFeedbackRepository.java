package com.knowledgepath.api.resource;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ResourceFeedbackRepository extends JpaRepository<ResourceFeedback, Long> {
  boolean existsByResource_IdAndUser_IdAndActionIgnoreCase(Long resourceId, Long userId, String action);

  @Query("""
      select f.resource from ResourceFeedback f
      where f.user.id = ?1 and lower(f.action) = 'favorite' and f.resource.verified = true
      order by f.id desc
      """)
  java.util.List<LearningResource> favoritesOf(Long userId);

  @Query("select count(distinct f.user.id) from ResourceFeedback f where f.resource.id = ?1 and lower(f.action) = ?2")
  long countUsers(Long resourceId, String action);
}
