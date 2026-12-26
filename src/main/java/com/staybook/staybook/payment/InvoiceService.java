package com.staybook.staybook.payment;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingNight;
import com.staybook.staybook.booking.BookingNightRepository;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.common.exception.ResourceNotFoundException;
import com.staybook.staybook.setting.SettingRepository;
import com.staybook.staybook.user.Role;
import com.staybook.staybook.user.User;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvoiceService {
    private final BookingRepository bookings;
    private final BookingNightRepository bookingNights;
    private final PaymentRepository payments;
    private final SurchargeRepository surcharges;
    private final SettingRepository settings;

    public InvoiceService(BookingRepository bookings, BookingNightRepository bookingNights,
            PaymentRepository payments, SurchargeRepository surcharges, SettingRepository settings) {
        this.bookings = bookings;
        this.bookingNights = bookingNights;
        this.payments = payments;
        this.surcharges = surcharges;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public Invoice load(String code, User actor) {
        if (actor == null || (actor.getRole() != Role.STAFF && actor.getRole() != Role.ADMIN))
            throw new BusinessException("Chỉ lễ tân hoặc quản trị mới được xem hóa đơn.");
        Booking booking = bookings.findByCode(code)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đặt phòng."));
        if (booking.getStatus() != BookingStatus.CHECKED_OUT)
            throw new BusinessException("Chỉ có thể in hóa đơn sau khi trả phòng.");

        List<Payment> paymentList = payments.findByBookingIdOrderByRecordedAtAsc(booking.getId());
        List<Surcharge> surchargeList = surcharges.findByBookingIdOrderByRecordedAtAsc(booking.getId());
        long deposit = paymentList.stream().filter(payment -> payment.getType() == PaymentType.DEPOSIT)
            .mapToLong(Payment::getAmount).sum();
        long additionalPayments = paymentList.stream()
            .filter(payment -> payment.getType() == PaymentType.EXTRA_PAYMENT
                || payment.getType() == PaymentType.ADJUSTMENT)
            .mapToLong(Payment::getAmount).sum();
        long refunds = paymentList.stream().filter(payment -> payment.getType() == PaymentType.REFUND)
            .mapToLong(Payment::getAmount).sum();
        long surchargeTotal = surchargeList.stream().mapToLong(Surcharge::getAmount).sum();
        long total = booking.getTotalRoomAmount() + surchargeTotal;
        long paid = deposit + additionalPayments - refunds;

        return new Invoice(booking, bookingNights.findByBookingIdOrderByDateAsc(booking.getId()),
            surchargeList, value("hotel.name"), value("hotel.address"), value("hotel.phone"),
            booking.getTotalRoomAmount(), surchargeTotal, total, deposit, additionalPayments, refunds,
            total - paid);
    }

    private String value(String key) {
        return settings.findByKey(key).map(setting -> setting.getValue()).orElse("");
    }

    public record Invoice(Booking booking, List<BookingNight> nights, List<Surcharge> surcharges,
            String hotelName, String hotelAddress, String hotelPhone, long roomTotal,
            long surchargeTotal, long total, long deposit, long additionalPayments,
            long refunds, long remaining) {}
}
