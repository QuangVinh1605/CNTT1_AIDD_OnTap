package com.pawcare.service;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.RescheduleHistoryResponse;
import com.pawcare.dto.RescheduleLogResponse;
import com.pawcare.dto.RescheduleRequest;
import com.pawcare.dto.RescheduleResponse;
import com.pawcare.entity.RescheduleLog;
import com.pawcare.entity.Stay;
import com.pawcare.exception.ApiException;
import com.pawcare.model.KennelType;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.RescheduleLogRepository;
import com.pawcare.repository.StayRepository;
import com.pawcare.util.DateParser;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
    Stay stay = findStayForUpdateOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
    }
    stay.setStatus(StayStatus.CANCELLED);
    return stayRepository.save(stay);
  }

  @Transactional
  public RescheduleResponse rescheduleStay(Long stayId, RescheduleRequest request) {
    Stay stay = findStayForUpdateOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be rescheduled");
    }
    if (request == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Request body is required");
    }
    LocalDate newDate = DateParser.parseStrictDate(request.getNewDate(), "newDate");
    if (newDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate cannot be before " + today);
    }
    if (newDate.equals(stay.getCheckInDate())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must differ from current checkInDate");
    }

    long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());
    if (daysBefore < 0) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot reschedule overdue stay");
    }
    if (stay.getRescheduleCount() >= 2) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit reached");
    }

    long usedCapacity =
        stayRepository.countByCheckInDateAndKennelTypeAndStatus(
            newDate, stay.getKennelType(), StayStatus.BOOKED);
    if (usedCapacity >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Daily capacity full for " + stay.getKennelType() + " on " + newDate);
    }

    int fee = calculateRescheduleFee(daysBefore, stay.getTotalPrice());
    LocalDate oldDate = stay.getCheckInDate();

    RescheduleLog log = new RescheduleLog();
    log.setStay(stay);
    log.setOldDate(oldDate);
    log.setNewDate(newDate);
    log.setDaysBefore((int) daysBefore);
    log.setFee(fee);
    log.setRescheduledOn(today);
    rescheduleLogRepository.save(log);

    stay.setCheckInDate(newDate);
    stay.setRescheduleCount(stay.getRescheduleCount() + 1);
    stay.setTotalFee(stay.getTotalFee() + fee);
    Stay updated = stayRepository.save(stay);

    List<RescheduleLogResponse> history = loadRescheduleHistory(stayId);
    return new RescheduleResponse(updated, fee, history);
  }

  @Transactional(readOnly = true)
  public RescheduleHistoryResponse getRescheduleHistory(Long stayId) {
    findStayOrThrow(stayId);
    return new RescheduleHistoryResponse(stayId, loadRescheduleHistory(stayId));
  }

  @Transactional
  public Stay completeStay(Long stayId, CompleteStayRequest request) {
    Stay stay = findStayForUpdateOrThrow(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be completed");
    }

    String rawCode =
        (request == null || request.getLoyaltyCode() == null) ? "" : request.getLoyaltyCode().trim();
    String appliedCode = null;
    int discount = 0;

    if (!rawCode.isEmpty()) {
      if (!"PAW10".equals(rawCode)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid loyalty code: " + rawCode);
      }
      if (stay.getNights() < 2) {
        throw new ApiException(
            HttpStatus.BAD_REQUEST, "Loyalty code PAW10 requires at least 2 nights");
      }
      discount = Math.min((int) Math.round(stay.getTotalPrice() * 0.10), 100_000);
      appliedCode = "PAW10";
    }

    stay.setLoyaltyCode(appliedCode);
    stay.setDiscount(discount);
    stay.setFinalAmount(stay.getTotalPrice() + stay.getTotalFee() - discount);
    stay.setStatus(StayStatus.COMPLETED);
    return stayRepository.save(stay);
  }

  private List<RescheduleLogResponse> loadRescheduleHistory(Long stayId) {
    return rescheduleLogRepository.findByStayIdOrderByIdAsc(stayId).stream()
        .map(RescheduleLogResponse::from)
        .toList();
  }

  private static int calculateRescheduleFee(long daysBefore, int totalPrice) {
    if (daysBefore >= 3) {
      return 0;
    }
    double rate = (daysBefore == 0) ? 0.30 : 0.15;
    return (int) Math.round(totalPrice * rate);
  }

  private Stay findStayOrThrow(Long stayId) {
    return stayRepository
        .findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found: " + stayId));
  }

  private Stay findStayForUpdateOrThrow(Long stayId) {
    return stayRepository
        .findByIdForUpdate(stayId)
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
