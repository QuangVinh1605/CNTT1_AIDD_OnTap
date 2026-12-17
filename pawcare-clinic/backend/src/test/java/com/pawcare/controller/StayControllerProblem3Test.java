package com.pawcare.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pawcare.entity.Stay;
import com.pawcare.exception.ApiException;
import com.pawcare.exception.GlobalExceptionHandler;
import com.pawcare.model.KennelType;
import com.pawcare.model.StayStatus;
import com.pawcare.service.StayService;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StayController.class)
@Import(GlobalExceptionHandler.class)
class StayControllerProblem3Test {
  @Autowired private MockMvc mockMvc;

  @MockBean private StayService stayService;

  @Test
  void completeWithPaw10Returns200AndFinalAmount() throws Exception {
    Stay completed = new Stay();
    completed.setId(2L);
    completed.setPetName("Bong");
    completed.setKennelType(KennelType.SMALL);
    completed.setCheckInDate(LocalDate.of(2026, 12, 29));
    completed.setNights(3);
    completed.setTotalPrice(600_000);
    completed.setTotalFee(90_000);
    completed.setLoyaltyCode("PAW10");
    completed.setDiscount(60_000);
    completed.setFinalAmount(630_000);
    completed.setStatus(StayStatus.COMPLETED);

    when(stayService.completeStay(eq(2L), any())).thenReturn(completed);

    mockMvc
        .perform(
            post("/api/stays/2/complete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"loyaltyCode\":\"PAW10\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.discount").value(60000))
        .andExpect(jsonPath("$.finalAmount").value(630000));
  }

  @Test
  void completeAllowsEmptyRequestBody() throws Exception {
    Stay completed = new Stay();
    completed.setId(1L);
    completed.setStatus(StayStatus.COMPLETED);
    completed.setFinalAmount(400_000);

    when(stayService.completeStay(eq(1L), any())).thenReturn(completed);

    mockMvc
        .perform(post("/api/stays/1/complete"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.finalAmount").value(400000));
  }

  @Test
  void completeErrorReturnsUniformJson() throws Exception {
    when(stayService.completeStay(eq(6L), any()))
        .thenThrow(
            new ApiException(HttpStatus.BAD_REQUEST, "Loyalty code PAW10 requires at least 2 nights"));

    mockMvc
        .perform(
            post("/api/stays/6/complete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"loyaltyCode\":\"PAW10\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Loyalty code PAW10 requires at least 2 nights"));
  }
}
