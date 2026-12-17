package com.pawcare.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class StayControllerProblem1Test {
  @Autowired private MockMvc mockMvc;

  @MockBean private StayService stayService;

  @Test
  void createStayReturns201WithCreatedJson() throws Exception {
    Stay stay = new Stay();
    stay.setId(10L);
    stay.setPetName("Tom");
    stay.setOwnerName("An");
    stay.setKennelType(KennelType.SMALL);
    stay.setCheckInDate(LocalDate.of(2026, 12, 24));
    stay.setNights(2);
    stay.setTotalPrice(400_000);
    stay.setStatus(StayStatus.BOOKED);
    when(stayService.createStay(any())).thenReturn(stay);

    mockMvc
        .perform(
            post("/api/stays")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"petName\":\"Tom\",\"ownerName\":\"An\",\"kennelType\":\"SMALL\",\"checkInDate\":\"2026-12-24\",\"nights\":2}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(10))
        .andExpect(jsonPath("$.totalPrice").value(400000));
  }

  @Test
  void apiExceptionReturnsUniformErrorJson() throws Exception {
    when(stayService.listStays(null, "UNKNOWN"))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "Invalid status: UNKNOWN"));

    mockMvc
        .perform(get("/api/stays").param("status", "UNKNOWN"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid status: UNKNOWN"));
  }

  @Test
  void malformedJsonReturnsUniform400ErrorJson() throws Exception {
    mockMvc
        .perform(
            post("/api/stays").contentType(MediaType.APPLICATION_JSON).content("{not-valid-json"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }
}
