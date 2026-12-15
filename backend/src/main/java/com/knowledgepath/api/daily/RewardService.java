package com.knowledgepath.api.daily;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.common.NotFoundException;
import com.knowledgepath.api.daily.DailyLearningDtos.DailyRecordResponse;
import com.knowledgepath.api.daily.DailyLearningDtos.PomodoroCommand;
import com.knowledgepath.api.logging.OperationAudit;
import com.knowledgepath.api.user.User;
import com.knowledgepath.api.user.UserAppState;
import com.knowledgepath.api.user.UserAppStateRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RewardService {
  private final EntityManager entities;
  private final RewardAccountRepository accounts;
  private final RewardEventRepository events;
  private final DailyLearningRecordRepository records;
  private final UserAppStateRepository preferences;

  public RewardService(EntityManager entities, RewardAccountRepository accounts,
      RewardEventRepository events, DailyLearningRecordRepository records,
      UserAppStateRepository preferences) {
    this.entities = entities;
    this.accounts = accounts;
    this.events = events;
    this.records = records;
    this.preferences = preferences;
  }

  // Lock the existing parent before reading any balance, path or pet to serialize first-use creation too.
  public void lock(User user) {
    if (entities.find(User.class, user.getId(), LockModeType.PESSIMISTIC_WRITE) == null) {
      throw new NotFoundException("User not found");
    }
  }

  @Transactional(readOnly = true)
  public int balance(User user) {
    return accounts.findByUser(user).map(RewardAccount::coins).orElseGet(() -> openingBalance(user));
  }

  @Transactional(readOnly = true)
  public int completedToday(User user) {
    return records.findByUserAndRecordDate(user, LocalDate.now())
        .map(DailyLearningRecord::getCompletedNodes).orElse(0);
  }

  @Transactional(readOnly = true)
  public int dailyGoal(User user) {
    return preferences.findByUser(user).map(UserAppState::getDailyGoal).orElse(UserAppState.DEFAULT_DAILY_GOAL);
  }

  public void onNodeCompleted(User user, Long nodeId) {
    if (nodeId == null) throw new BadRequestException("无效的学习节点");
    lock(user);
    String key = "node:" + nodeId;
    if (!events.existsByUserAndEventKey(user, key)) {
      post(user, account(user), key, 30, 1, 0);
    }
  }

  public int spend(User user, int amount) {
    if (amount <= 0) throw new BadRequestException("无效的消费金额");
    lock(user);
    RewardAccount account = account(user);
    post(user, account, "spend:" + UUID.randomUUID(), -amount, 0, 0);
    return account.coins();
  }

  @Transactional(readOnly = true)
  public DailyRecordResponse today(User user) {
    RewardAccount account = accounts.findByUser(user).orElseGet(() -> new RewardAccount(user, openingBalance(user)));
    return snapshot(user, account);
  }

  public DailyRecordResponse pomodoro(User user, PomodoroCommand command) {
    lock(user);
    RewardAccount account = account(user);
    if (account.changeTimer(command, System.currentTimeMillis())) {
      post(user, account, "pomodoro:" + command.revision(), 3, 0, 1);
    }
    return snapshot(user, account);
  }

  private RewardAccount account(User user) {
    return accounts.findByUser(user)
        .orElseGet(() -> accounts.save(new RewardAccount(user, openingBalance(user))));
  }

  // Preserve legacy balances without sharing the preference entity's optimistic revision.
  private int openingBalance(User user) {
    return preferences.findByUser(user).map(UserAppState::getCoins).orElse(UserAppState.DEFAULT_COINS);
  }

  private void post(User user, RewardAccount account, String key, int delta, int nodes, int pomodoros) {
    LocalDateTime now = LocalDateTime.now();
    account.adjust(delta);
    events.save(new RewardEvent(user, key, delta, account.coins(), now));
    DailyLearningRecord record = records.findByUserAndRecordDate(user, now.toLocalDate())
        .orElseGet(() -> new DailyLearningRecord(user, now.toLocalDate()));
    record.recordEvent(nodes, pomodoros, delta);
    records.save(record);
    OperationAudit.reward(key, delta, account.coins());
  }

  private DailyRecordResponse snapshot(User user, RewardAccount account) {
    LocalDate date = LocalDate.now();
    DailyLearningRecord record = records.findByUserAndRecordDate(user, date)
        .orElseGet(() -> new DailyLearningRecord(user, date));
    return new DailyRecordResponse(date, record.getCompletedNodes(), record.getPomodoroCount(),
        record.getCoinDelta(), record.getUpdatedAt(), account.coins(), account.timer(System.currentTimeMillis()));
  }
}
