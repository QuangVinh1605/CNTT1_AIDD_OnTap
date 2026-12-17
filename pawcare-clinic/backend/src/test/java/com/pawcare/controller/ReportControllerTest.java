package com.pawcare.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pawcare.dto.DailyReportResponse;
import com.pawcare.dto.DailyReportResponse.KennelCapacity;
import com.pawcare.dto.DailyReportResponse.RevenueSummary;
import com.pawcare.exception.ApiException;
import com.pawcare.exception.GlobalExceptionHandler;
import com.pawcare.model.KennelType;
import com.pawcare.service.ReportService;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReportController.class)
@Import(GlobalExceptionHandler.class)
class ReportControllerTest {
  @Autowired private MockMvc mockMvc;

  @MockBean private ReportService reportService;

  @Test
  void dailyReportReturnsCapacityAndRevenueShape() throws Exception {
    DailyReportResponse response =
        new DailyReportResponse(
            LocalDate.of(2026, 12, 29),
            Map.of(
                KennelType.SMALL, new KennelCapacity(0, 4, 4),
                KennelType.LARGE, new KennelCapacity(0, 4, 4)),
            new RevenueSummary(1, 600_000, 90_000, 60_000, 630_000));
    when(reportService.getDailyReport("2026-12-29")).thenReturn(response);

    mockMvc
        .perform(get("/api/reports/daily").param("date", "2026-12-29"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.date").value("2026-12-29"))
        .andExpect(jsonPath("$.capacity.SMALL.available").value(4))
        .andExpect(jsonPath("$.revenue.netRevenue").value(630000));
  }

  @Test
  void missingDateReturns400ErrorJson() throws Exception {
    when(reportService.getDailyReport(null))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "date is required (YYYY-MM-DD)"));

    mockMvc
        .perform(get("/api/reports/daily"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("date is required (YYYY-MM-DD)"));
  }
}
