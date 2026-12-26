package com.staybook.staybook.report;

import java.math.BigDecimal;
import java.util.List;

public record ReportSummary(
    List<DailyReportMetric> dailyMetrics,
    List<MonthlyReportMetric> monthlyMetrics,
    List<BookingStatusMetric> statusMetrics,
    long totalBookings,
    long cancelledCount,
    long noShowCount,
    long expiredCount,
    BigDecimal cancelledPercent,
    BigDecimal noShowPercent,
    BigDecimal expiredPercent,
    String mostBookedRoomType,
    long mostBookedRoomTypeCount,
    long guestOnlineCount,
    long staffAssistedCount,
    BigDecimal guestOnlinePercent,
    BigDecimal staffAssistedPercent
) {}
