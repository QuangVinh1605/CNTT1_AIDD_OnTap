package com.pawcare.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pawcare.dto.RescheduleHistoryResponse;
import com.pawcare.dto.RescheduleRequest;
import com.pawcare.dto.RescheduleResponse;
import com.pawcare.entity.RescheduleLog;
import com.pawcare.entity.Stay;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleLogRepository;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

class StayServiceProblem2Test {
  private StayRepository stayRepository;
  private RescheduleLogRepository rescheduleLogRepository;
  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayRepository = mock(StayRepository.class);
    rescheduleLogRepository = mock(RescheduleLogRepository.class);
    stayService = new StayService(stayRepository, rescheduleLogRepository, "2026-12-20");
  }

  @Test
  void rescheduleThreeDaysBeforeChargesZeroFeeAndUsesPessimisticLock() {
    Stay stay = stay(1L, KennelType.SMALL, "2026-12-23", 400_000, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(stay));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            LocalDate.of(2026, 12, 27), KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.save(any(RescheduleLog.class)))
        .thenAnswer(
            inv -> {
              RescheduleLog log = inv.getArgument(0);
              log.setId(1L);
              return log;
            });
    when(rescheduleLogRepository.findByStayIdOrderByIdAsc(1L))
        .thenAnswer(inv -> List.of(log(1L, stay, "2026-12-23", "2026-12-27", 3, 0, "2026-12-20")));

    RescheduleResponse res = stayService.rescheduleStay(1L, request("2026-12-27"));

    verify(stayRepository).findByIdForUpdate(1L);
    assertEquals(0, res.getFee());
    assertEquals(1, res.getStay().getRescheduleCount());
    assertEquals(LocalDate.of(2026, 12, 27), res.getStay().getCheckInDate());
    assertEquals(1, res.getHistory().size());

    ArgumentCaptor<RescheduleLog> logCaptor = ArgumentCaptor.forClass(RescheduleLog.class);
    verify(rescheduleLogRepository).save(logCaptor.capture());
    assertEquals(LocalDate.of(2026, 12, 23), logCaptor.getValue().getOldDate());
    assertEquals(3, logCaptor.getValue().getDaysBefore());
  }

  @Test
  void rescheduleOneDayBeforeCharges15PercentAndAccumulatesTotalFee() {
    Stay stay = stay(2L, KennelType.SMALL, "2026-12-21", 600_000, StayStatus.BOOKED, 1, 90_000);
    when(stayRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(stay));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            LocalDate.of(2026, 12, 29), KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.save(any(RescheduleLog.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.findByStayIdOrderByIdAsc(2L)).thenReturn(List.of());

    RescheduleResponse res = stayService.rescheduleStay(2L, request("2026-12-29"));

    assertEquals(90_000, res.getFee());
    assertEquals(180_000, res.getStay().getTotalFee());
    assertEquals(2, res.getStay().getRescheduleCount());
  }

  @Test
  void rescheduleSameDayCharges30PercentAndChecksKennelTypeSeparately() {
    Stay lucky = stay(3L, KennelType.LARGE, "2026-12-20", 500_000, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(lucky));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            LocalDate.of(2026, 12, 26), KennelType.LARGE, StayStatus.BOOKED))
        .thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.save(any(RescheduleLog.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.findByStayIdOrderByIdAsc(3L)).thenReturn(List.of());

    RescheduleResponse res = stayService.rescheduleStay(3L, request("2026-12-26"));

    assertEquals(150_000, res.getFee());
    assertEquals(150_000, res.getStay().getTotalFee());
  }

  @Test
  void rescheduleBlocksThirdAttemptAndNonBookedWith409() {
    Stay maxed = stay(1L, KennelType.SMALL, "2026-12-28", 400_000, StayStatus.BOOKED, 2, 0);
    Stay cancelled = stay(4L, KennelType.SMALL, "2026-12-28", 200_000, StayStatus.CANCELLED, 0, 0);
    when(stayRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(maxed));
    when(stayRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(cancelled));

    assertEquals(
        HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(1L, request("2026-12-30")))
            .getStatus());
    assertEquals(
        HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(4L, request("2026-12-30")))
            .getStatus());
  }

  @Test
  void rescheduleBlocksOverdueStayWith409() {
    Stay overdue = stay(9L, KennelType.SMALL, "2026-12-19", 200_000, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(overdue));

    ApiException ex =
        assertThrows(
            ApiException.class, () -> stayService.rescheduleStay(9L, request("2026-12-27")));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @Test
  void rescheduleRejectsNullBodyInvalidDateSameDateOrPastNewDateWith400() {
    Stay bong = stay(2L, KennelType.SMALL, "2026-12-22", 600_000, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(bong));

    assertEquals(
        HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(2L, null)).getStatus());
    assertEquals(
        HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(2L, request("2026-02-31")))
            .getStatus());
    assertEquals(
        HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(2L, request("2026-12-22")))
            .getStatus());
    assertEquals(
        HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> stayService.rescheduleStay(2L, request("2026-12-19")))
            .getStatus());
  }

  @Test
  void rescheduleBlocksFullTargetCapacityWith409() {
    Stay milo = stay(1L, KennelType.SMALL, "2026-12-25", 400_000, StayStatus.BOOKED, 0, 0);
    when(stayRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(milo));
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            LocalDate.of(2026, 12, 26), KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(4L);

    ApiException ex =
        assertThrows(
            ApiException.class, () -> stayService.rescheduleStay(1L, request("2026-12-26")));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @Test
  void getRescheduleHistoryReturnsOrderedHistoryOr404WhenMissing() {
    Stay milo = stay(1L, KennelType.SMALL, "2026-12-27", 400_000, StayStatus.BOOKED, 1, 0);
    when(stayRepository.findById(1L)).thenReturn(Optional.of(milo));
    when(rescheduleLogRepository.findByStayIdOrderByIdAsc(1L))
        .thenReturn(List.of(log(1L, milo, "2026-12-25", "2026-12-27", 5, 0, "2026-12-20")));
    when(stayRepository.findById(999L)).thenReturn(Optional.empty());

    RescheduleHistoryResponse res = stayService.getRescheduleHistory(1L);
    assertEquals(1L, res.getStayId());
    assertEquals(1, res.getHistory().size());

    assertEquals(
        HttpStatus.NOT_FOUND,
        assertThrows(ApiException.class, () -> stayService.getRescheduleHistory(999L)).getStatus());
  }

  private static RescheduleRequest request(String newDate) {
    RescheduleRequest req = new RescheduleRequest();
    req.setNewDate(newDate);
    return req;
  }

  private static Stay stay(
      Long id,
      KennelType type,
      String checkInDate,
      int totalPrice,
      StayStatus status,
      int rescheduleCount,
      int totalFee) {
    Stay s = new Stay();
    s.setId(id);
    s.setPetName("Pet" + id);
    s.setOwnerName("Owner" + id);
    s.setKennelType(type);
    s.setCheckInDate(LocalDate.parse(checkInDate));
    s.setNights(2);
    s.setTotalPrice(totalPrice);
    s.setStatus(status);
    s.setRescheduleCount(rescheduleCount);
    s.setTotalFee(totalFee);
    return s;
  }

  private static RescheduleLog log(
      Long id,
      Stay stay,
      String oldDate,
      String newDate,
      int daysBefore,
      int fee,
      String rescheduledOn) {
    RescheduleLog log = new RescheduleLog();
    log.setId(id);
    log.setStay(stay);
    log.setOldDate(LocalDate.parse(oldDate));
    log.setNewDate(LocalDate.parse(newDate));
    log.setDaysBefore(daysBefore);
    log.setFee(fee);
    log.setRescheduledOn(LocalDate.parse(rescheduledOn));
    return log;
  }
}
