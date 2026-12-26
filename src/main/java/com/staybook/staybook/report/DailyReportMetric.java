package com.staybook.staybook.report;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyReportMetric(LocalDate date, int occupiedRooms, int availableRooms,
                                BigDecimal occupancyPercent, long revenue) {}
