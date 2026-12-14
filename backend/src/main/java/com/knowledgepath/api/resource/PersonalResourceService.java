package com.knowledgepath.api.resource;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.resource.ResourceDtos.ResourceResponse;
import com.knowledgepath.api.resource.ResourceDtos.SearchItem;
import com.knowledgepath.api.user.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PersonalResourceService {
  private final PersonalResourceRepository repository;
  private final ResourceTickets tickets;
  private final ResourceFeedbackRepository feedback;
  private final EntityManager entities;

  public PersonalResourceService(PersonalResourceRepository repository, ResourceTickets tickets,
      ResourceFeedbackRepository feedback, EntityManager entities) {
    this.feedback = feedback;
    this.repository = repository;
    this.tickets = tickets;
    this.entities = entities;
  }

  @Transactional(readOnly = true)
  public List<SearchItem> list(User user) {
    var favorites = new LinkedHashMap<String, SearchItem>();
    for (PersonalResource saved : repository.findByUserOrderByCreatedAtDescIdDesc(user)) {
      SearchItem entry = item(user, saved);
      favorites.put(entry.resourceKey(), entry);
    }
    // Previous clients recorded only favorite feedback. Include this user's public bookmarks
    // without modifying their history, duplicating entries, or copying historical tags.
    for (LearningResource saved : feedback.favoritesOf(user.getId())) {
      String key = PersonalResource.hashUrl(saved.getUrl());
      if (favorites.containsKey(key)) continue;
      ResourceResponse resource = new ResourceResponse(
          saved.getId(), saved.getType(), saved.getTitle(), saved.getDescription(), saved.getUrl(),
          saved.getPlatform(), null, saved.getQualityScore(), 0, null, 0, 0, 0, saved.isVerified(),
          saved.isDirectVideo(), null, saved.getViewCount(), saved.getDurationSeconds());
      String ticket = tickets.issue(user, resource);
      if (ticket != null) favorites.put(key, new SearchItem(resource, ticket));
    }
    return List.copyOf(favorites.values());
  }

  @Transactional
  public SearchItem save(User user, String ticket) {
    ResourceResponse resource = tickets.resolve(user, ticket);
    String hash = PersonalResource.hashUrl(resource.url());
    // Serialize a user's first save and simultaneous retries before the first lookup.
    if (entities.find(User.class, user.getId(), LockModeType.PESSIMISTIC_WRITE) == null) {
      throw new NotFoundException("账号不存在");
    }
    PersonalResource saved = repository.findByUserAndUrlHash(user, hash).orElseGet(() -> {
      String json = tickets.snapshot(resource);
      if (json == null) throw new BadRequestException("资源信息过长，无法保存");
      return repository.save(new PersonalResource(user, hash, json));
    });
    return item(user, saved);
  }

  private SearchItem item(User user, PersonalResource saved) {
    ResourceResponse resource = tickets.restore(saved.resourceJson());
    return new SearchItem(resource, tickets.issue(user, resource));
  }
}
