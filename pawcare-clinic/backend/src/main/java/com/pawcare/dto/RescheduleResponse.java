package com.pawcare.dto;

import com.pawcare.entity.Stay;
import java.util.List;

public class RescheduleResponse {
  private final Stay stay;
  private final int fee;
  private final List<RescheduleLogResponse> history;

  public RescheduleResponse(Stay stay, int fee, List<RescheduleLogResponse> history) {
    this.stay = stay;
    this.fee = fee;
    this.history = history;
  }

  public Stay getStay() {
    return stay;
  }

  public int getFee() {
    return fee;
  }

  public List<RescheduleLogResponse> getHistory() {
    return history;
  }
}
