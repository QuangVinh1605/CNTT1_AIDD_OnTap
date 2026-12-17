package com.pawcare.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pawcare.dto.CreateStayRequest;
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
import org.springframework.http.HttpStatus;

class StayServiceProblem1Test {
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
  void listStaysTrimsPetNameAndDefaultsToAllStatuses() {
    Stay milo = new Stay();
    milo.setId(1L);
    milo.setPetName("Milo");
    when(stayRepository.findByPetNameContainingIgnoreCaseOrderByIdAsc("milo"))
        .thenReturn(List.of(milo));

    List<Stay> result = stayService.listStays(" milo ", "  ");

    assertEquals(1, result.size());
    assertEquals("Milo", result.get(0).getPetName());
  }

  @Test
  void listStaysSupportsStatusOnlyAndCombinedFilters() {
    when(stayRepository.findByStatusOrderByIdAsc(StayStatus.BOOKED)).thenReturn(List.of());
    when(stayRepository.findByPetNameContainingIgnoreCaseAndStatusOrderByIdAsc(
            "milo", StayStatus.BOOKED))
        .thenReturn(List.of());

    stayService.listStays("  ", "BOOKED");
    stayService.listStays("milo", "BOOKED");

    verify(stayRepository).findByStatusOrderByIdAsc(StayStatus.BOOKED);
    verify(stayRepository)
        .findByPetNameContainingIgnoreCaseAndStatusOrderByIdAsc("milo", StayStatus.BOOKED);
  }

  @Test
  void listStaysRejectsInvalidStatusWith400() {
    ApiException ex =
        assertThrows(ApiException.class, () -> stayService.listStays(null, "UNKNOWN"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void createStayComputesLargeAndSmallPricesIncludingTodayCheckIn() {
    CreateStayRequest largeReq = new CreateStayRequest();
    largeReq.setPetName(" Tom ");
    largeReq.setOwnerName(" Nguyen An ");
    largeReq.setKennelType("LARGE");
    largeReq.setCheckInDate("2026-12-26");
    largeReq.setNights(3);

    CreateStayRequest smallTodayReq = validCreateRequest("2026-12-20", 1);

    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(any(), any(), eqBooked()))
        .thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay createdLarge = stayService.createStay(largeReq);
    Stay createdSmall = stayService.createStay(smallTodayReq);

    assertEquals("Tom", createdLarge.getPetName());
    assertEquals("Nguyen An", createdLarge.getOwnerName());
    assertEquals(KennelType.LARGE, createdLarge.getKennelType());
    assertEquals(750_000, createdLarge.getTotalPrice());
    assertEquals(StayStatus.BOOKED, createdLarge.getStatus());

    assertEquals(200_000, createdSmall.getTotalPrice());
    assertEquals(LocalDate.of(2026, 12, 20), createdSmall.getCheckInDate());
  }

  @Test
  void createStayRejectsInvalidFieldsAndPastDateWith400() {
    CreateStayRequest past = validCreateRequest("2026-12-19", 2);
    CreateStayRequest blankPet = validCreateRequest("2026-12-24", 2);
    blankPet.setPetName("   ");
    CreateStayRequest badKennel = validCreateRequest("2026-12-24", 2);
    badKennel.setKennelType("XL");
    CreateStayRequest nullNights = validCreateRequest("2026-12-24", 2);
    nullNights.setNights(null);

    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.createStay(past)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.createStay(blankPet)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.createStay(badKennel)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.createStay(nullNights)).getStatus());
  }

  @Test
  void createStayRejectsOutOfRangeNightsWith400() {
    CreateStayRequest zero = validCreateRequest("2026-12-24", 0);
    CreateStayRequest tooMany = validCreateRequest("2026-12-24", 31);
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.createStay(zero)).getStatus());
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class, () -> stayService.createStay(tooMany)).getStatus());
  }

  @Test
  void createStayRejectsWhenKennelCapacityFullWith409() {
    CreateStayRequest req = validCreateRequest("2026-12-26", 1);
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            LocalDate.of(2026, 12, 26), KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(4L);

    ApiException ex = assertThrows(ApiException.class, () -> stayService.createStay(req));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @Test
  void cancelStayUsesPessimisticLockAndTransitionsBookedToCancelledWithoutDeleting() {
    Stay booked = new Stay();
    booked.setId(1L);
    booked.setStatus(StayStatus.BOOKED);
    when(stayRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(booked));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay cancelled = stayService.cancelStay(1L);

    assertEquals(StayStatus.CANCELLED, cancelled.getStatus());
    verify(stayRepository).findByIdForUpdate(1L);
    verify(stayRepository, never()).delete(any());
    verify(stayRepository, never()).deleteById(any());
  }

  @Test
  void cancelStayRejectsCancelledOrCompletedWith409AndMissingWith404() {
    Stay cancelled = new Stay();
    cancelled.setId(4L);
    cancelled.setStatus(StayStatus.CANCELLED);
    Stay completed = new Stay();
    completed.setId(5L);
    completed.setStatus(StayStatus.COMPLETED);

    when(stayRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(cancelled));
    when(stayRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(completed));
    when(stayRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> stayService.cancelStay(4L)).getStatus());
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> stayService.cancelStay(5L)).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> stayService.cancelStay(999L)).getStatus());
  }

  private static StayStatus eqBooked() {
    return org.mockito.ArgumentMatchers.eq(StayStatus.BOOKED);
  }

  private CreateStayRequest validCreateRequest(String checkInDate, int nights) {
    CreateStayRequest req = new CreateStayRequest();
    req.setPetName("Chip");
    req.setOwnerName("Le Binh");
    req.setKennelType("SMALL");
    req.setCheckInDate(checkInDate);
    req.setNights(nights);
    return req;
  }
}
