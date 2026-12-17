package com.pawcare.service;

import com.pawcare.dto.CreateStayRequest;
import com.pawcare.entity.Stay;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleLogRepository;
import com.pawcare.repository.StayRepository;
import com.pawcare.util.DateParser;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StayService {
  private static final int MAX_CAPACITY_PER_TYPE = 4;

  private final StayRepository stayRepository;
  private final RescheduleLogRepository rescheduleLogRepository;
  private final LocalDate today;

  public StayService(
      StayRepository stayRepository,
      RescheduleLogRepository rescheduleLogRepository,
      @Value("${pawcare.today:2026-12-20}") String configuredToday) {
    this.stayRepository = stayRepository;
    this.rescheduleLogRepository = rescheduleLogRepository;
    this.today = DateParser.parseStrictDate(configuredToday, "pawcare.today");
  }

  @Transactional(readOnly = true)
  public List<Stay> listStays(String petName, String status) {
    String trimmedPet = petName == null ? "" : petName.trim();
    StayStatus parsedStatus = parseOptionalStatus(status);

    if (!trimmedPet.isEmpty() && parsedStatus != null) {
      return stayRepository.findByPetNameContainingIgnoreCaseAndStatusOrderByIdAsc(
          trimmedPet, parsedStatus);
    }
    if (!trimmedPet.isEmpty()) {
      return stayRepository.findByPetNameContainingIgnoreCaseOrderByIdAsc(trimmedPet);
    }
    if (parsedStatus != null) {
      return stayRepository.findByStatusOrderByIdAsc(parsedStatus);
    }
    return stayRepository.findAllByOrderByIdAsc();
  }

  @Transactional
  public Stay createStay(CreateStayRequest request) {
    if (request == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Request body is required");
    }
    String petName = requireText(request.getPetName(), "petName", 100);
    String ownerName = requireText(request.getOwnerName(), "ownerName", 100);
    KennelType kennelType = parseKennelType(request.getKennelType());
    LocalDate checkInDate = DateParser.parseStrictDate(request.getCheckInDate(), "checkInDate");
    if (checkInDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "checkInDate cannot be before " + today);
    }
    Integer nights = request.getNights();
    if (nights == null || nights < 1 || nights > 30) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "nights must be between 1 and 30");
    }

    long usedCapacity =
        stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            checkInDate, kennelType, StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Daily capacity full for " + kennelType + " on " + checkInDate);
    }

    Stay stay = new Stay();
    stay.setPetName(petName);
    stay.setOwnerName(ownerName);
    stay.setKennelType(kennelType);
    stay.setCheckInDate(checkInDate);
    stay.setNights(nights);
    stay.setTotalPrice(kennelType.getPricePerNight() * nights);
    stay.setStatus(StayStatus.BOOKED);
    return stayRepository.save(stay);
  }

  @Transactional
  public Stay cancelStay(Long stayId) {
    Stay stay = findStayOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
    }
    stay.setStatus(StayStatus.CANCELLED);
    return stayRepository.save(stay);
  }

  private Stay findStayOrThrow(Long stayId) {
    return stayRepository
        .findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found: " + stayId));
  }

  private static String requireText(String raw, String fieldName, int maxLength) {
    if (raw == null || raw.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is required");
    }
    String trimmed = raw.trim();
    if (trimmed.length() > maxLength) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST, fieldName + " exceeds max length " + maxLength);
    }
    return trimmed;
  }

  private static KennelType parseKennelType(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
    try {
      return KennelType.valueOf(raw.trim());
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
  }

  private static StayStatus parseOptionalStatus(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return StayStatus.valueOf(raw.trim());
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status: " + raw.trim());
    }
  }
}
