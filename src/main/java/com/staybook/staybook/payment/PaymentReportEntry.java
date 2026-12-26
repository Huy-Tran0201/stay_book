package com.staybook.staybook.payment;

import java.time.LocalDateTime;

public record PaymentReportEntry(LocalDateTime recordedAt, PaymentType type, long amount) {}
