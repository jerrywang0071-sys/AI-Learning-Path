package com.knowledgepath.api.pet;

import static com.knowledgepath.api.pet.PetMeter.POINT;

import com.knowledgepath.api.common.BadRequestException;
import com.knowledgepath.api.user.User;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;

@Entity
@Table(name = "pet_states")
public class PetState {
  private static final int NEED_DECAY = 30 * POINT / 86_400;
  private static final int SICK_SECONDS = 3 * 86_400;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private User user;

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "hp", nullable = false))
  @AttributeOverride(name = "fraction", column = @Column(name = "hp_fraction", nullable = false, columnDefinition = "integer default 0"))
  private PetMeter hp = new PetMeter(100);

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "hunger", nullable = false))
  @AttributeOverride(name = "fraction", column = @Column(name = "hunger_fraction", nullable = false, columnDefinition = "integer default 0"))
  private PetMeter hunger = new PetMeter(80);

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "thirst", nullable = false))
  @AttributeOverride(name = "fraction", column = @Column(name = "thirst_fraction", nullable = false, columnDefinition = "integer default 0"))
  private PetMeter thirst = new PetMeter(80);

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "mood", nullable = false))
  @AttributeOverride(name = "fraction", column = @Column(name = "mood_fraction", nullable = false, columnDefinition = "integer default 0"))
  private PetMeter mood = new PetMeter(80);

  private Long lastTick;
  private Long sickSince;
  private Long sicknessSeed;
  private LocalDate lastGoalDate;

  @Column(nullable = false, columnDefinition = "integer default 0")
  private int revivalDays;

  @Column(nullable = false, columnDefinition = "bigint default 0")
  private long actionVersion;

  @Column(nullable = false)
  private int experience = 0;

  @Column(nullable = false)
  private boolean sick = false;

  @Column(nullable = false)
  private boolean dead = false;

  @Column(length = 36)
  private String activeAssetId;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  @Column(nullable = false)
  private LocalDateTime updatedAt;

  protected PetState() {
  }

  public PetState(User user) {
    this.user = user;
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

  public int getHp() {
    return dead ? 0 : Math.max(1, hp.rounded());
  }

  public int getHunger() {
    return hunger.rounded();
  }

  public int getThirst() {
    return thirst.rounded();
  }

  public int getMood() {
    return mood.rounded();
  }

  public int getExperience() {
    return experience;
  }

  public boolean isSick() {
    return sick;
  }

  public boolean isDead() {
    return dead;
  }

  public String getActiveAssetId() {
    return activeAssetId;
  }

  public long getActionVersion() {
    return actionVersion;
  }

  void advance(long now) {
    if (lastTick == null) {
      // Upgrade existing pets without charging them for time before server accounting.
      lastTick = now;
      sicknessSeed = ThreadLocalRandom.current().nextLong();
      if (dead || hp.units() == 0) die();
      sickSince = sick ? now : null;
      return;
    }
    if (now <= lastTick) return;
    ZoneId zone = ZoneId.systemDefault();
    while (!dead && lastTick < now) {
      LocalDate tomorrow = Instant.ofEpochSecond(lastTick).atZone(zone).toLocalDate().plusDays(1);
      long midnight = tomorrow.atStartOfDay(zone).toEpochSecond();
      long deadline = sickSince == null ? Long.MAX_VALUE : sickSince + SICK_SECONDS;
      long end = Math.min(now, Math.min(midnight, deadline));
      elapse((int) (end - lastTick));
      lastTick = end;
      if (end == deadline) {
        hp.addUnits(-40 * POINT);
        sick = false;
        sickSince = null;
      }
      if (hp.units() == 0) {
        die();
      } else if (!sick && end == midnight) {
        checkSickness(tomorrow);
      }
    }
    lastTick = now;
  }

  private void checkSickness(LocalDate date) {
    long age = ChronoUnit.DAYS.between(createdAt.toLocalDate(), date);
    // A rolled-back purchase must not let a client reroll the day's outcome.
    int roll = new SplittableRandom(sicknessSeed ^ date.toEpochDay()).nextInt(5);
    if (roll < Math.min(4, age - 3)) {
      sick = true;
      sickSince = lastTick;
    }
  }

  private void elapse(int seconds) {
    int startSeconds = seconds;
    // At most 880 recovery seconds. Settle all remaining time in a single step.
    while (seconds > 0 && hp.units() < 100 * POINT && Math.min(hunger.units(), thirst.units()) > 80 * POINT) {
      boolean fast = hp.units() < 80 * POINT;
      int cost = NEED_DECAY + (fast ? POINT / 50 : 0);
      hunger.addUnits(-cost);
      thirst.addUnits(-cost);
      hp.addUnits(fast ? POINT : POINT / 40);
      seconds--;
    }
    int safeSeconds = Math.max(0, (Math.min(hunger.units(), thirst.units()) - 10 * POINT) / NEED_DECAY);
    int untilDeath = safeSeconds + (hp.units() + NEED_DECAY - 1) / NEED_DECAY;
    int recoveringSeconds = startSeconds - seconds;
    seconds = Math.min(seconds, untilDeath);
    mood.addUnits(-(seconds + recoveringSeconds) * (POINT / 100));
    hp.addUnits(-Math.max(0, seconds - safeSeconds) * NEED_DECAY);
    hunger.addUnits(-seconds * NEED_DECAY);
    thirst.addUnits(-seconds * NEED_DECAY);
  }

  private void die() {
    dead = true;
    sick = false;
    sickSince = null;
    hp = new PetMeter(0);
    revivalDays = 0;
    lastGoalDate = null;
  }

  void onNodeCompleted(LocalDate today, boolean metGoal) {
    if (dead) {
      if (!metGoal || (lastGoalDate != null && !today.isAfter(lastGoalDate))) return;
      revivalDays = today.minusDays(1).equals(lastGoalDate) ? revivalDays + 1 : 1;
      lastGoalDate = today;
      if (revivalDays < 3) return;
      dead = false;
      hp = new PetMeter(100);
      hunger = new PetMeter(80);
      thirst = new PetMeter(80);
      mood = new PetMeter(80);
    }
    mood.addUnits(8 * POINT);
    hunger.addUnits(-2 * POINT);
    thirst.addUnits(-2 * POINT);
    experience = (int) Math.min(Integer.MAX_VALUE, (long) experience + 25);
    actionVersion++;
  }

  int act(String action, long expectedVersion) {
    if (expectedVersion != actionVersion) throw new BadRequestException("宠物状态已变化，请刷新后再试");
    if (dead) throw new BadRequestException("宠物已死亡，连续三天达成每日目标后可复活");
    int price = switch (action) {
      case "food" -> {
        hunger.addUnits(25 * POINT);
        mood.addUnits(5 * POINT);
        yield 10;
      }
      case "water" -> {
        thirst.addUnits(25 * POINT);
        mood.addUnits(5 * POINT);
        yield 5;
      }
      case "cure" -> {
        if (!sick) throw new BadRequestException("宠物没有生病");
        sick = false;
        sickSince = null;
        hp.addUnits(20 * POINT);
        mood.addUnits(10 * POINT);
        yield 30;
      }
      case "touch", "pet" -> {
        if ("touch".equals(action)) {
          hunger.addUnits(-3 * POINT);
          thirst.addUnits(-3 * POINT);
        }
        mood.addUnits(5 * POINT);
        yield 0;
      }
      default -> throw new BadRequestException("未知宠物操作");
    };
    actionVersion++;
    return price;
  }

  void setActiveAssetId(String activeAssetId) {
    this.activeAssetId = activeAssetId;
  }
}
