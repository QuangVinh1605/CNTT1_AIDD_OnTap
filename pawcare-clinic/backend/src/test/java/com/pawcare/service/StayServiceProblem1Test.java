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
  void listStaysRejectsInvalidStatusWith400() {
    ApiException ex =
        assertThrows(ApiException.class, () -> stayService.listStays(null, "UNKNOWN"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void createStayComputesPriceAndSavesBookedStay() {
    CreateStayRequest req = new CreateStayRequest();
    req.setPetName(" Tom ");
    req.setOwnerName(" Nguyen An ");
    req.setKennelType("LARGE");
    req.setCheckInDate("2026-12-26");
    req.setNights(3);

    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            LocalDate.of(2026, 12, 26), KennelType.LARGE, StayStatus.BOOKED))
        .thenReturn(0L);
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay created = stayService.createStay(req);

    assertEquals("Tom", created.getPetName());
    assertEquals("Nguyen An", created.getOwnerName());
    assertEquals(KennelType.LARGE, created.getKennelType());
    assertEquals(750_000, created.getTotalPrice());
    assertEquals(StayStatus.BOOKED, created.getStatus());
  }

  @Test
  void createStayRejectsPastDateWith400() {
    CreateStayRequest req = validCreateRequest("2026-12-19", 2);
    ApiException ex = assertThrows(ApiException.class, () -> stayService.createStay(req));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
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
  void cancelStayTransitionsBookedToCancelledWithoutDeleting() {
    Stay booked = new Stay();
    booked.setId(1L);
    booked.setStatus(StayStatus.BOOKED);
    when(stayRepository.findById(1L)).thenReturn(Optional.of(booked));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay cancelled = stayService.cancelStay(1L);

    assertEquals(StayStatus.CANCELLED, cancelled.getStatus());
    verify(stayRepository, never()).delete(any());
    verify(stayRepository, never()).deleteById(any());
  }

  @Test
  void cancelStayRejectsNonBookedWith409AndMissingWith404() {
    Stay cancelled = new Stay();
    cancelled.setId(4L);
    cancelled.setStatus(StayStatus.CANCELLED);
    when(stayRepository.findById(4L)).thenReturn(Optional.of(cancelled));
    when(stayRepository.findById(999L)).thenReturn(Optional.empty());

    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> stayService.cancelStay(4L)).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> stayService.cancelStay(999L)).getStatus());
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
