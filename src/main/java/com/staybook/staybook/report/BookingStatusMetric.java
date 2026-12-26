package com.staybook.staybook.report;

import com.staybook.staybook.booking.BookingStatus;

public record BookingStatusMetric(BookingStatus status, String label, long count) {}
