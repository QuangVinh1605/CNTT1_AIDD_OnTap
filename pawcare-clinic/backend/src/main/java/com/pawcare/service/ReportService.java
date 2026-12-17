package com.pawcare.service;

import com.pawcare.dto.DailyReportResponse;
import com.pawcare.dto.DailyReportResponse.KennelCapacity;
import com.pawcare.dto.DailyReportResponse.RevenueSummary;
import com.pawcare.entity.Stay;
import com.pawcare.model.KennelType;
import com.pawcare.model.StayStatus;
import com.pawcare.repository.StayRepository;
import com.pawcare.util.DateParser;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {
  private static final int MAX_DAILY_CAPACITY = 4;

  private final StayRepository stayRepository;

  public ReportService(StayRepository stayRepository) {
    this.stayRepository = stayRepository;
  }

  @Transactional(readOnly = true)
  public DailyReportResponse getDailyReport(String rawDate) {
    LocalDate date = DateParser.parseStrictDate(rawDate, "date");

    Map<KennelType, KennelCapacity> capacity = new EnumMap<>(KennelType.class);
    for (KennelType type : KennelType.values()) {
      long used =
          stayRepository.countByCheckInDateAndKennelTypeAndStatus(date, type, StayStatus.BOOKED);
      capacity.put(
          type,
          new KennelCapacity(used, Math.max(0, MAX_DAILY_CAPACITY - used), MAX_DAILY_CAPACITY));
    }

    List<Stay> completed =
        stayRepository.findByCheckInDateAndStatusOrderByIdAsc(date, StayStatus.COMPLETED);
    int baseRevenue = 0;
    int totalRescheduleFee = 0;
    int totalDiscount = 0;
    int netRevenue = 0;

    for (Stay stay : completed) {
      baseRevenue += stay.getTotalPrice();
      totalRescheduleFee += stay.getTotalFee();
      totalDiscount += stay.getDiscount();
      int effectiveFinal =
          stay.getFinalAmount() != null
              ? stay.getFinalAmount()
              : (stay.getTotalPrice() + stay.getTotalFee() - stay.getDiscount());
      netRevenue += effectiveFinal;
    }

    RevenueSummary revenue =
        new RevenueSummary(
            completed.size(), baseRevenue, totalRescheduleFee, totalDiscount, netRevenue);
    return new DailyReportResponse(date, capacity, revenue);
  }
}
