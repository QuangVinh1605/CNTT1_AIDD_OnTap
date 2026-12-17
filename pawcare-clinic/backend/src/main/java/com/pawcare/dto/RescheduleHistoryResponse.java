package com.pawcare.dto;

import java.util.List;

public class RescheduleHistoryResponse {
  private final Long stayId;
  private final List<RescheduleLogResponse> history;

  public RescheduleHistoryResponse(Long stayId, List<RescheduleLogResponse> history) {
    this.stayId = stayId;
    this.history = history;
  }

  public Long getStayId() {
    return stayId;
  }

  public List<RescheduleLogResponse> getHistory() {
    return history;
  }
}
