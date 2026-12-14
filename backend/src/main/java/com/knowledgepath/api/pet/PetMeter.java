package com.knowledgepath.api.pet;

import jakarta.persistence.Embeddable;

/** Keep the old integer columns and carry fractions across requests, even after a restart. */
@Embeddable
class PetMeter {
  // Smallest common unit for 30 points/day, 0.01, 0.02 and 0.025 points/second.
  static final int POINT = 14_400;
  private int value;
  private int fraction;

  protected PetMeter() {
  }

  PetMeter(int value) {
    this.value = value;
  }

  int units() {
    return value * POINT + fraction;
  }

  int rounded() {
    return (units() + POINT / 2) / POINT;
  }

  void addUnits(int delta) {
    int result = Math.max(0, Math.min(100 * POINT, units() + delta));
    value = result / POINT;
    fraction = result % POINT;
  }
}
