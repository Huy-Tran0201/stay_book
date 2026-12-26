package com.staybook.staybook.booking;

import java.time.LocalDateTime;
import java.time.LocalTime;

public class CancellationPolicy {

    public long refundEligibleAmount(Booking booking, LocalDateTime cancelAt, long refundHours) {
        return refundEligibleAmount(booking, cancelAt, refundHours, booking == null ? 0 : booking.getDepositAmount());
    }

    public long refundEligibleAmount(Booking booking, LocalDateTime cancelAt, long refundHours,
                                     long recordedDepositAmount) {
        return refundEligibleAmount(booking, cancelAt, refundHours, recordedDepositAmount,
            LocalTime.of(14, 0));
    }

    public long refundEligibleAmount(Booking booking, LocalDateTime cancelAt, long refundHours,
                                     long recordedDepositAmount, LocalTime checkInTime) {
        if (booking == null || cancelAt == null || booking.getStatus() == BookingStatus.PENDING_DEPOSIT) {
            return 0;
        }

        if (checkInTime == null) throw new IllegalArgumentException("Giờ nhận phòng không được để trống.");
        LocalDateTime checkInAt = booking.getCheckInDate().atTime(checkInTime);
        LocalDateTime refundDeadline = checkInAt.minusHours(refundHours);
        if (!cancelAt.isAfter(refundDeadline)) {
            return Math.max(0, recordedDepositAmount);
        }
        return 0;
    }

    public long facilityCancelRefund(Booking booking, long recordedDepositAmount) {
        if (booking == null || booking.getStatus() == BookingStatus.PENDING_DEPOSIT) {
            return 0;
        }
        return Math.max(0, recordedDepositAmount);
    }

    public long refundEligibleAmount(Booking booking, CancelCause cause, LocalDateTime cancelAt,
                                     long refundHours, long recordedDepositAmount) {
        if (cause == CancelCause.FACILITY_CANCEL) {
            return facilityCancelRefund(booking, recordedDepositAmount);
        }
        return refundEligibleAmount(booking, cancelAt, refundHours, recordedDepositAmount);
    }
}
