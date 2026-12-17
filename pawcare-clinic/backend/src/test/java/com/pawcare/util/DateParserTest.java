package com.pawcare.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pawcare.exception.ApiException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class DateParserTest {
  @Test
  void parsesValidStrictIsoDate() {
    assertEquals(LocalDate.of(2026, 12, 20), DateParser.parseStrictDate("2026-12-20", "checkInDate"));
  }

  @Test
  void trimsAndParsesValidDate() {
    assertEquals(LocalDate.of(2026, 12, 20), DateParser.parseStrictDate(" 2026-12-20 ", "checkInDate"));
  }

  @Test
  void rejectsInvalidCalendarDateFeb31With400() {
    ApiException ex =
        assertThrows(ApiException.class, () -> DateParser.parseStrictDate("2026-02-31", "checkInDate"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }

  @Test
  void rejectsBlankDateWith400() {
    ApiException ex =
        assertThrows(ApiException.class, () -> DateParser.parseStrictDate("   ", "date"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
  }
}
