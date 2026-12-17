package com.pawcare.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pawcare.dto.RescheduleHistoryResponse;
import com.pawcare.dto.RescheduleLogResponse;
import com.pawcare.dto.RescheduleResponse;
import com.pawcare.entity.Stay;
import com.pawcare.exception.GlobalExceptionHandler;
import com.pawcare.model.KennelType;
import com.pawcare.model.StayStatus;
import com.pawcare.service.StayService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StayController.class)
@Import(GlobalExceptionHandler.class)
class StayControllerProblem2Test {
  @Autowired private MockMvc mockMvc;

  @MockBean private StayService stayService;

  @Test
  void rescheduleEndpointReturnsFeeAndHistory() throws Exception {
    Stay bong = new Stay();
    bong.setId(2L);
    bong.setKennelType(KennelType.SMALL);
    bong.setCheckInDate(LocalDate.of(2026, 12, 29));
    bong.setStatus(StayStatus.BOOKED);
    bong.setTotalFee(90_000);
    bong.setRescheduleCount(1);

    RescheduleLogResponse log =
        new RescheduleLogResponse(
            1L,
            2L,
            LocalDate.of(2026, 12, 22),
            LocalDate.of(2026, 12, 29),
            2,
            90_000,
            LocalDate.of(2026, 12, 20));
    when(stayService.rescheduleStay(eq(2L), any()))
        .thenReturn(new RescheduleResponse(bong, 90_000, List.of(log)));

    mockMvc
        .perform(
            post("/api/stays/2/reschedule")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newDate\":\"2026-12-29\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(90000))
        .andExpect(jsonPath("$.stay.totalFee").value(90000))
        .andExpect(jsonPath("$.history[0].stayId").value(2));
  }

  @Test
  void reschedulesEndpointReturnsStayIdAndHistory() throws Exception {
    when(stayService.getRescheduleHistory(2L)).thenReturn(new RescheduleHistoryResponse(2L, List.of()));

    mockMvc
        .perform(get("/api/stays/2/reschedules"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stayId").value(2))
        .andExpect(jsonPath("$.history").isArray());
  }
}
