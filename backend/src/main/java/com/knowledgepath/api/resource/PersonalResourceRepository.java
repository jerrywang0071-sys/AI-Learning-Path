package com.knowledgepath.api.resource;

import com.knowledgepath.api.user.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

interface PersonalResourceRepository extends Repository<PersonalResource, Long> {
  List<PersonalResource> findByUserOrderByCreatedAtDescIdDesc(User user);

  Optional<PersonalResource> findByUserAndUrlHash(User user, String urlHash);

  PersonalResource save(PersonalResource resource);
}
