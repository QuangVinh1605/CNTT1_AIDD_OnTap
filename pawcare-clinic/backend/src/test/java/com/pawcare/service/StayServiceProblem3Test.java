package com.pawcare.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.entity.Stay;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleLogRepository;
import com.pawcare.repository.StayRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class StayServiceProblem3Test {
  private StayRepository stayRepository;
  private StayService stayService;

  @BeforeEach
  void setUp() {
    stayRepository = mock(StayRepository.class);
    stayService =
        new StayService(stayRepository, mock(RescheduleLogRepository.class), "2026-12-20");
  }

  @Test
  void completeStayWithPaw10Applies10PercentDiscountAndIncludesTotalFee() {
    Stay bong = stay(2L, 3, 600_000, 90_000, StayStatus.BOOKED);
    when(stayRepository.findById(2L)).thenReturn(Optional.of(bong));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay completed = stayService.completeStay(2L, request(" PAW10 "));

    assertEquals(StayStatus.COMPLETED, completed.getStatus());
    assertEquals("PAW10", completed.getLoyaltyCode());
    assertEquals(60_000, completed.getDiscount());
    assertEquals(630_000, completed.getFinalAmount());
  }

  @Test
  void completeStayCapsPaw10DiscountAt100000() {
    Stay longStay = stay(12L, 6, 1_500_000, 0, StayStatus.BOOKED);
    when(stayRepository.findById(12L)).thenReturn(Optional.of(longStay));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay completed = stayService.completeStay(12L, request("PAW10"));

    assertEquals(100_000, completed.getDiscount());
    assertEquals(1_400_000, completed.getFinalAmount());
  }

  @Test
  void completeStayWithoutCodeSetsZeroDiscountAndNullLoyaltyCode() {
    Stay stay = stay(1L, 2, 400_000, 0, StayStatus.BOOKED);
    when(stayRepository.findById(1L)).thenReturn(Optional.of(stay));
    when(stayRepository.save(any(Stay.class))).thenAnswer(inv -> inv.getArgument(0));

    Stay completed = stayService.completeStay(1L, null);

    assertEquals(StayStatus.COMPLETED, completed.getStatus());
    assertNull(completed.getLoyaltyCode());
    assertEquals(0, completed.getDiscount());
    assertEquals(400_000, completed.getFinalAmount());
  }

  @Test
  void completeStayRejectsPaw10OnSingleNightStayWith400() {
    Stay oneNight = stay(6L, 1, 200_000, 0, StayStatus.BOOKED);
    when(stayRepository.findById(6L)).thenReturn(Optional.of(oneNight));

    ApiException ex =
        assertThrows(ApiException.class, () -> stayService.completeStay(6L, request("PAW10")));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void completeStayRejectsInvalidLoyaltyCodeWith400() {
    Stay stay = stay(6L, 2, 400_000, 0, StayStatus.BOOKED);
    when(stayRepository.findById(6L)).thenReturn(Optional.of(stay));

    ApiException ex =
        assertThrows(ApiException.class, () -> stayService.completeStay(6L, request("VIP50")));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void completeStayRejectsNonBookedWith409AndMissingWith404() {
    Stay completed = stay(5L, 2, 500_000, 0, StayStatus.COMPLETED);
    when(stayRepository.findById(5L)).thenReturn(Optional.of(completed));
    when(stayRepository.findById(999L)).thenReturn(Optional.empty());

    assertEquals(
        HttpStatus.CONFLICT,
        assertThrows(ApiException.class, () -> stayService.completeStay(5L, null)).getStatus());
    assertEquals(
        HttpStatus.NOT_FOUND,
        assertThrows(ApiException.class, () -> stayService.completeStay(999L, null)).getStatus());
  }

  private static CompleteStayRequest request(String code) {
    CompleteStayRequest req = new CompleteStayRequest();
    req.setLoyaltyCode(code);
    return req;
  }

  private static Stay stay(Long id, int nights, int totalPrice, int totalFee, StayStatus status) {
    Stay s = new Stay();
    s.setId(id);
    s.setKennelType(KennelType.SMALL);
    s.setNights(nights);
    s.setTotalPrice(totalPrice);
    s.setTotalFee(totalFee);
    s.setStatus(status);
    return s;
  }
}
