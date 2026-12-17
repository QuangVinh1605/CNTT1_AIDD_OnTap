package com.pawcare.dto;

import com.pawcare.entity.RescheduleLog;
import java.time.LocalDate;

public class RescheduleLogResponse {
  private final Long id;
  private final Long stayId;
  private final LocalDate oldDate;
  private final LocalDate newDate;
  private final int daysBefore;
  private final int fee;
  private final LocalDate rescheduledOn;

  public RescheduleLogResponse(
      Long id,
      Long stayId,
      LocalDate oldDate,
      LocalDate newDate,
      int daysBefore,
      int fee,
      LocalDate rescheduledOn) {
    this.id = id;
    this.stayId = stayId;
    this.oldDate = oldDate;
    this.newDate = newDate;
    this.daysBefore = daysBefore;
    this.fee = fee;
    this.rescheduledOn = rescheduledOn;
  }

  public static RescheduleLogResponse from(RescheduleLog log) {
    return new RescheduleLogResponse(
        log.getId(),
        log.getStay().getId(),
        log.getOldDate(),
        log.getNewDate(),
        log.getDaysBefore(),
        log.getFee(),
        log.getRescheduledOn());
  }

  public Long getId() {
    return id;
  }

  public Long getStayId() {
    return stayId;
  }

  public LocalDate getOldDate() {
    return oldDate;
  }

  public LocalDate getNewDate() {
    return newDate;
  }

  public int getDaysBefore() {
    return daysBefore;
  }

  public int getFee() {
    return fee;
  }

  public LocalDate getRescheduledOn() {
    return rescheduledOn;
  }
}
