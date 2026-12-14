package com.knowledgepath.api.daily;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.daily.DailyLearningDtos.PomodoroCommand;
import com.knowledgepath.api.daily.DailyLearningDtos.PomodoroState;
import com.knowledgepath.api.user.AppStateConflictException;
import com.knowledgepath.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "reward_accounts")
public class RewardAccount {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false, unique = true)
  private User user;

  @Column(nullable = false)
  private int coins;

  // One active clock per account, independent of preference or balance changes.
  @Column(nullable = false)
  private long timerRevision;
  @Column(nullable = false)
  private int studyMinutes = 25;
  @Column(nullable = false)
  private int breakMinutes = 5;
  @Column(nullable = false)
  private int sessions;
  @Column(nullable = false)
  private boolean onBreak;
  @Column(nullable = false)
  private long remainingMillis = studyMinutes * 60_000L;
  private Long startedAtMillis;

  protected RewardAccount() {}

  RewardAccount(User user, int openingBalance) {
    this.user = user;
    this.coins = openingBalance;
  }

  int coins() {
    return coins;
  }

  void adjust(int delta) {
    long result = (long) coins + delta;
    if (result < 0) throw new BadRequestException("金币不足");
    if (result > Integer.MAX_VALUE) throw new BadRequestException("金币已达上限");
    coins = (int) result;
  }

  private long left(long now) {
    if (startedAtMillis == null) return remainingMillis;
    return Math.max(0L, remainingMillis - Math.max(0L, now - startedAtMillis));
  }

  PomodoroState timer(long now) {
    return new PomodoroState(timerRevision, startedAtMillis != null, onBreak,
        (int) ((left(now) + 999) / 1000), studyMinutes, breakMinutes, sessions);
  }

  // A successful focus transition alone authorizes credit. Pauses keep sub-second precision.
  boolean changeTimer(PomodoroCommand command, long now) {
    if (command.revision() != timerRevision) {
      throw new AppStateConflictException("番茄钟已更新，请刷新后重试");
    }
    if (!"configure".equals(command.action())
        && (command.studyMinutes() != null || command.breakMinutes() != null)) {
      throw new BadRequestException("仅设置操作可修改时长");
    }
    boolean earned = false;
    switch (command.action()) {
      case "start" -> {
        requireStopped();
        startedAtMillis = now;
      }
      case "pause" -> {
        if (startedAtMillis == null || left(now) == 0) {
          throw new BadRequestException("只能暂停尚未结束的番茄钟");
        }
        remainingMillis = left(now);
        startedAtMillis = null;
      }
      case "reset" -> {
        startedAtMillis = null;
        onBreak = false;
        remainingMillis = studyMinutes * 60_000L;
      }
      case "configure" -> {
        requireStopped();
        if (command.studyMinutes() == null && command.breakMinutes() == null) {
          throw new BadRequestException("请提供番茄钟时长");
        }
        if (command.studyMinutes() != null && studyMinutes != command.studyMinutes()) {
          studyMinutes = command.studyMinutes();
          if (!onBreak) remainingMillis = studyMinutes * 60_000L;
        }
        if (command.breakMinutes() != null && breakMinutes != command.breakMinutes()) {
          breakMinutes = command.breakMinutes();
          if (onBreak) remainingMillis = breakMinutes * 60_000L;
        }
      }
      case "finish" -> {
        if (startedAtMillis == null || left(now) != 0) {
          throw new BadRequestException("番茄钟尚未完成");
        }
        earned = !onBreak;
        if (earned) sessions++;
        onBreak = !onBreak;
        int nextBreak = sessions % 4 == 0 ? 15 : breakMinutes;
        remainingMillis = (onBreak ? nextBreak : studyMinutes) * 60_000L;
        startedAtMillis = now;
      }
      default -> throw new BadRequestException("无效的番茄钟操作");
    }
    timerRevision++;
    return earned;
  }

  private void requireStopped() {
    if (startedAtMillis != null) throw new BadRequestException("请先暂停番茄钟");
  }
}
