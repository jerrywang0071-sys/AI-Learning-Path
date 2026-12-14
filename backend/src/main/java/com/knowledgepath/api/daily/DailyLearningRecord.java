package com.knowledgepath.api.daily;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "daily_learning_records",
    uniqueConstraints = @UniqueConstraint(name = "uk_daily_learning_records_user_date", columnNames = {"user_id", "record_date"}))
public class DailyLearningRecord {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  @Column(name = "record_date", nullable = false)
  private LocalDate recordDate;

  @Column(nullable = false)
  private int completedNodes;

  @Column(nullable = false)
  private int pomodoroCount;

  @Column(nullable = false)
  private int coinDelta;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  @Column(nullable = false)
  private LocalDateTime updatedAt;

  protected DailyLearningRecord() {
  }

  public DailyLearningRecord(User user, LocalDate recordDate) {
    this.user = user;
    this.recordDate = recordDate;
  }

  @PrePersist
  void prePersist() {
    LocalDateTime now = LocalDateTime.now();
    createdAt = now;
    updatedAt = now;
  }

  @PreUpdate
  void preUpdate() {
    updatedAt = LocalDateTime.now();
  }

  public Long getId() {
    return id;
  }

  public LocalDate getRecordDate() {
    return recordDate;
  }

  public int getCompletedNodes() {
    return completedNodes;
  }

  public int getPomodoroCount() {
    return pomodoroCount;
  }

  public int getCoinDelta() {
    return coinDelta;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  void recordEvent(int nodes, int pomodoros, int delta) {
    try {
      completedNodes = Math.addExact(completedNodes, nodes);
      pomodoroCount = Math.addExact(pomodoroCount, pomodoros);
      coinDelta = Math.addExact(coinDelta, delta);
    } catch (ArithmeticException error) {
      throw new BadRequestException("历史统计记录已达到数值上限，无法继续结算");
    }
  }
}
