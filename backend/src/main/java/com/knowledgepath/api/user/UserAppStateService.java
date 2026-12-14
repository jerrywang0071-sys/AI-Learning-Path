package com.knowledgepath.api.user;

import com.knowledgepath.api.daily.RewardService;
import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.conversation.ConversationRepository;
import com.knowledgepath.api.learning.LearningPathRepository;
import com.knowledgepath.api.user.UserDtos.AppStateRequest;
import com.knowledgepath.api.user.UserDtos.AppStateResponse;
import com.knowledgepath.api.user.UserDtos.AppStateNavigationRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAppStateService {
  private final UserAppStateRepository repository;
  private final ConversationRepository conversationRepository;
  private final LearningPathRepository learningPathRepository;
  private final RewardService rewards;

  public UserAppStateService(
      UserAppStateRepository repository,
      ConversationRepository conversationRepository,
      LearningPathRepository learningPathRepository,
      RewardService rewards) {
    this.repository = repository;
    this.conversationRepository = conversationRepository;
    this.learningPathRepository = learningPathRepository;
    this.rewards = rewards;
  }

  @Transactional
  public AppStateResponse current(User user) {
    UserAppState state = findOrCreate(user);
    return repairInvalidPointers(user, state) ? flushAndRespond(user, state) : toResponse(user, state);
  }

  @Transactional
  public AppStateResponse update(User user, AppStateRequest request) {
    UserAppState state = findOrCreate(user);
    long updateSequence = validateUpdate(state, request.expectedRevision(), request.updateSequence());
    state.update(
        request.selectedModel(),
        request.customApiBaseUrl(),
        request.customApiModel(),
        request.mbtiType(),
        request.dailyGoal(),
        updateSequence);
    return flushAndRespond(user, state);
  }

  @Transactional
  public AppStateResponse updateNavigation(User user, AppStateNavigationRequest request) {
    UserAppState state = findOrCreate(user);
    long updateSequence = validateUpdate(state, request.expectedRevision(), request.updateSequence());
    Long conversationId = request.currentConversationId();
    Long pathId = request.currentLearningPathId();
    if (pathId != null && !learningPathRepository.existsByIdAndUser(pathId, user)) {
      throw new NotFoundException("Learning path not found");
    }
    if (conversationId != null) {
      var conversation = conversationRepository.findByIdAndUser(conversationId, user)
          .orElseThrow(() -> new NotFoundException("Conversation not found"));
      if (pathId != null && !pathId.equals(conversation.getLearningPathId())) {
        throw new BadRequestException("该路径未关联到当前对话");
      }
    }
    state.updateNavigation(conversationId, pathId, updateSequence);
    return flushAndRespond(user, state);
  }

  @Transactional
  public void clearCurrentConversation(User user, Long conversationId) {
    repository.findByUser(user).ifPresent(state -> {
      if (state.clearConversationIfCurrent(conversationId)) {
        flushAndRespond(user, state);
      }
    });
  }

  @Transactional
  public void clearLearningPathIfCurrent(User user, Long learningPathId) {
    repository.findByUser(user).ifPresent(state -> {
      if (state.clearLearningPathIfCurrent(learningPathId)) {
        flushAndRespond(user, state);
      }
    });
  }

  private AppStateResponse toResponse(User user, UserAppState state) {
    return new AppStateResponse(
        state.getSelectedModel(),
        state.getCustomApiBaseUrl(),
        state.getCustomApiModel(),
        state.getMbtiType(),
        state.getDailyGoal(),
        rewards.balance(user),
        state.getCurrentConversationId(),
        state.getCurrentLearningPathId(),
        null,
        state.getUpdatedAt(),
        state.getRevision(),
        state.getLastUpdateSequence());
  }

  private UserAppState findOrCreate(User user) {
    rewards.lock(user);
    return repository.findByUser(user).orElseGet(() -> repository.save(new UserAppState(user)));
  }

  private long validateUpdate(UserAppState state, Long expectedRevision, Long requestedSequence) {
    if (expectedRevision != null && expectedRevision != state.getRevision()) {
      throw new AppStateConflictException(
          "App state revision conflict: expected " + expectedRevision + ", current " + state.getRevision());
    }
    long last = state.getLastUpdateSequence();
    long nextSequence;
    if (requestedSequence == null) {
      // 兼容旧客户端：未携带序列时自动递增；序列耗尽时拒绝而非溢出锁死（评审 W1-02）
      if (last == Long.MAX_VALUE) {
        throw new AppStateConflictException("App state update sequence exhausted");
      }
      nextSequence = last + 1;
    } else {
      nextSequence = requestedSequence;
    }
    if (nextSequence > 9_007_199_254_740_991L || nextSequence - last > 1000) {
      throw new AppStateConflictException("App state update sequence is too far ahead");
    }
    if (nextSequence <= last) {
      throw new AppStateConflictException(
          "App state update is stale: sequence " + nextSequence
              + " is not newer than " + last);
    }
    return nextSequence;
  }

  private AppStateResponse flushAndRespond(User user, UserAppState state) {
    try {
      repository.flush();
    } catch (ObjectOptimisticLockingFailureException exception) {
      throw new AppStateConflictException("App state was updated concurrently; reload and retry");
    }
    return toResponse(user, state);
  }

  private boolean repairInvalidPointers(User user, UserAppState state) {
    // 双指针同时失效时只递增一次序列（评审 W1-07）
    long sequenceBefore = state.getLastUpdateSequence();
    boolean changed = false;
    if (state.getCurrentConversationId() != null
        && !conversationRepository.existsByIdAndUser(state.getCurrentConversationId(), user)) {
      changed = state.clearConversationIfCurrent(state.getCurrentConversationId());
    }
    if (state.getCurrentLearningPathId() != null
        && !learningPathRepository.existsByIdAndUser(state.getCurrentLearningPathId(), user)) {
      changed = state.clearLearningPathIfCurrent(state.getCurrentLearningPathId()) || changed;
    }
    if (changed) {
      state.normalizeSequenceAfterRepair(sequenceBefore);
    }
    return changed;
  }
}
