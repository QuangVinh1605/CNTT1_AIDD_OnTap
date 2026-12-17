package com.pawcare.dto;

import com.pawcare.model.KennelType;
import java.time.LocalDate;
import java.util.Map;

public class DailyReportResponse {
  private final LocalDate date;
  private final Map<KennelType, KennelCapacity> capacity;
  private final RevenueSummary revenue;

  public DailyReportResponse(
      LocalDate date, Map<KennelType, KennelCapacity> capacity, RevenueSummary revenue) {
    this.date = date;
    this.capacity = capacity;
    this.revenue = revenue;
  }

  public LocalDate getDate() {
    return date;
  }

  public Map<KennelType, KennelCapacity> getCapacity() {
    return capacity;
  }

  public RevenueSummary getRevenue() {
    return revenue;
  }

  public static class KennelCapacity {
    private final long used;
    private final long available;
    private final int max;

    public KennelCapacity(long used, long available, int max) {
      this.used = used;
      this.available = available;
      this.max = max;
    }

    public long getUsed() {
      return used;
    }

    public long getAvailable() {
      return available;
    }

    public int getMax() {
      return max;
    }
  }

  public static class RevenueSummary {
    private final int completedCount;
    private final int baseRevenue;
    private final int totalRescheduleFee;
    private final int totalDiscount;
    private final int netRevenue;

    public RevenueSummary(
        int completedCount,
        int baseRevenue,
        int totalRescheduleFee,
        int totalDiscount,
        int netRevenue) {
      this.completedCount = completedCount;
      this.baseRevenue = baseRevenue;
      this.totalRescheduleFee = totalRescheduleFee;
      this.totalDiscount = totalDiscount;
      this.netRevenue = netRevenue;
    }

    public int getCompletedCount() {
      return completedCount;
    }

    public int getBaseRevenue() {
      return baseRevenue;
    }

    public int getTotalRescheduleFee() {
      return totalRescheduleFee;
    }

    public int getTotalDiscount() {
      return totalDiscount;
    }

    public int getNetRevenue() {
      return netRevenue;
    }
  }
}
