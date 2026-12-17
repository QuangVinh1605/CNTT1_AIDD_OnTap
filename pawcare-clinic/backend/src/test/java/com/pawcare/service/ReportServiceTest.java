package com.pawcare.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pawcare.dto.DailyReportResponse;
import com.pawcare.entity.Stay;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ReportServiceTest {
  private StayRepository stayRepository;
  private ReportService reportService;

  @BeforeEach
  void setUp() {
    stayRepository = mock(StayRepository.class);
    reportService = new ReportService(stayRepository);
  }

  @Test
  void dailyReportAggregatesCapacityAndRevenueIncludingNullFinalAmountFallback() {
    LocalDate date = LocalDate.of(2026, 12, 29);
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            date, KennelType.SMALL, StayStatus.BOOKED))
        .thenReturn(0L);
    when(stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            date, KennelType.LARGE, StayStatus.BOOKED))
        .thenReturn(1L);

    Stay completedWithFinal = new Stay();
    completedWithFinal.setTotalPrice(600_000);
    completedWithFinal.setTotalFee(90_000);
    completedWithFinal.setDiscount(60_000);
    completedWithFinal.setFinalAmount(630_000);

    Stay preSeededCompleted = new Stay();
    preSeededCompleted.setTotalPrice(500_000);
    preSeededCompleted.setTotalFee(0);
    preSeededCompleted.setDiscount(0);
    preSeededCompleted.setFinalAmount(null);

    when(stayRepository.findByCheckInDateAndStatusOrderByIdAsc(date, StayStatus.COMPLETED))
        .thenReturn(List.of(completedWithFinal, preSeededCompleted));

    DailyReportResponse report = reportService.getDailyReport("2026-12-29");

    assertEquals(date, report.getDate());
    assertEquals(0, report.getCapacity().get(KennelType.SMALL).getUsed());
    assertEquals(4, report.getCapacity().get(KennelType.SMALL).getAvailable());
    assertEquals(1, report.getCapacity().get(KennelType.LARGE).getUsed());
    assertEquals(3, report.getCapacity().get(KennelType.LARGE).getAvailable());

    assertEquals(2, report.getRevenue().getCompletedCount());
    assertEquals(1_100_000, report.getRevenue().getBaseRevenue());
    assertEquals(90_000, report.getRevenue().getTotalRescheduleFee());
    assertEquals(60_000, report.getRevenue().getTotalDiscount());
    assertEquals(1_130_000, report.getRevenue().getNetRevenue());
  }

  @Test
  void dailyReportRejectsMissingOrInvalidDateWith400() {
    assertEquals(
        HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> reportService.getDailyReport(null)).getStatus());
    assertEquals(
        HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> reportService.getDailyReport("2026-02-31"))
            .getStatus());
  }
}
