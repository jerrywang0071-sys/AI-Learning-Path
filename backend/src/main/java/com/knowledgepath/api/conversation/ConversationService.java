package com.knowledgepath.api.conversation;

import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.learning.LearningPathRepository;
import com.knowledgepath.api.user.User;
import com.knowledgepath.api.user.UserAppStateService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationService {
  private final ConversationRepository repository;
  private final LearningPathRepository learningPathRepository;
  private final UserAppStateService appStateService;

  public ConversationService(
      ConversationRepository repository,
      LearningPathRepository learningPathRepository,
      UserAppStateService appStateService) {
    this.repository = repository;
    this.learningPathRepository = learningPathRepository;
    this.appStateService = appStateService;
  }

  @Transactional(readOnly = true)
  public List<ConversationDtos.ConversationResponse> list(User user) {
    return repository.findTop20ByUserOrderByUpdatedAtDesc(user).stream().map(this::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public ConversationDtos.ConversationResponse get(User user, Long id) {
    return toResponse(find(user, id));
  }

  @Transactional
  public ConversationDtos.ConversationResponse create(User user, ConversationDtos.ConversationRequest request) {
    requireOwnedPath(user, request.learningPathId());
    Conversation conversation = new Conversation(user, request.topic(), request.title(), request.learningPathId());
    return toResponse(repository.save(conversation));
  }

  @Transactional
  public ConversationDtos.ConversationResponse update(User user, Long id, ConversationDtos.ConversationRequest request) {
    Conversation conversation = find(user, id);
    requireOwnedPath(user, request.learningPathId());
    conversation.update(request.topic(), request.title(), request.learningPathId());
    return toResponse(conversation);
  }

  @Transactional
  public ConversationDtos.MessageResponse addMessage(User user, Long id, ConversationDtos.MessageRequest request) {
    Conversation conversation = find(user, id);
    ConversationMessage message = conversation.addMessage(request.text(), request.userMessage());
    return toMessageResponse(message);
  }

  @Transactional
  public void delete(User user, Long id) {
    Conversation conversation = find(user, id);
    appStateService.clearCurrentConversation(user, conversation.getId());
    repository.delete(conversation);
  }

  private Conversation find(User user, Long id) {
    return repository.findByIdAndUser(id, user).orElseThrow(() -> new NotFoundException("Conversation not found"));
  }

  private void requireOwnedPath(User user, Long learningPathId) {
    if (learningPathId != null && !learningPathRepository.existsByIdAndUser(learningPathId, user)) {
      throw new NotFoundException("Learning path not found");
    }
  }

  private ConversationDtos.ConversationResponse toResponse(Conversation conversation) {
    return new ConversationDtos.ConversationResponse(
        conversation.getId(),
        conversation.getTopic(),
        conversation.getTitle(),
        conversation.getLearningPathId(),
        conversation.getLearningPathId() == null ? 0
            : learningPathRepository.completedNodes(conversation.getUser(), conversation.getLearningPathId()),
        conversation.getMessages().stream().map(this::toMessageResponse).toList(),
        conversation.getCreatedAt(),
        conversation.getUpdatedAt());
  }

  private ConversationDtos.MessageResponse toMessageResponse(ConversationMessage message) {
    return new ConversationDtos.MessageResponse(
        message.getId(),
        message.getMessageOrder(),
        message.getText(),
        message.isUserMessage(),
        message.getCreatedAt());
  }
}
