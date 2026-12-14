package com.knowledgepath.api.daily;

import com.knowledgepath.api.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

@Entity
@Table(name = "reward_events", uniqueConstraints =
    @UniqueConstraint(name = "uk_reward_event", columnNames = {"user_id", "event_key"}))
public class RewardEvent {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(name = "event_key", nullable = false, length = 64)
  private String eventKey;

  @Column(nullable = false)
  private int coinDelta;

  @Column(nullable = false)
  private int balanceAfter;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  protected RewardEvent() {}

  RewardEvent(User user, String eventKey, int coinDelta, int balanceAfter, LocalDateTime createdAt) {
    this.user = user;
    this.eventKey = eventKey;
    this.coinDelta = coinDelta;
    this.balanceAfter = balanceAfter;
    this.createdAt = createdAt;
  }
}
