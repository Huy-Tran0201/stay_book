package com.staybook.staybook.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingNight;
import com.staybook.staybook.booking.BookingNightRepository;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingSource;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.room.Room;
import com.staybook.staybook.room.RoomType;
import com.staybook.staybook.setting.Setting;
import com.staybook.staybook.setting.SettingRepository;
import com.staybook.staybook.user.Role;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class InvoiceServiceTest {
    @Test
    void refusesToCreateAnInvoiceBeforeCheckout() {
        Booking booking = booking(BookingStatus.CHECKED_IN);
        BookingRepository bookings = mock(BookingRepository.class);
        BookingNightRepository nights = mock(BookingNightRepository.class);
        PaymentRepository payments = mock(PaymentRepository.class);
        SurchargeRepository surcharges = mock(SurchargeRepository.class);
        SettingRepository settings = mock(SettingRepository.class);
        when(bookings.findByCode(booking.getCode())).thenReturn(Optional.of(booking));
        InvoiceService service = service(bookings, nights, payments, surcharges, settings);

        assertThrows(BusinessException.class, () -> service.load(booking.getCode(), staff()));
        verifyNoInteractions(nights, payments, surcharges, settings);
    }

    @Test
    void summarizesRoomNightsSurchargesAndRecordedPaymentsForCheckedOutBooking() {
        Booking booking = booking(BookingStatus.CHECKED_OUT);
        BookingNight night = new BookingNight(booking, booking.getCheckInDate(), 800_000);
        User staff = staff();
        BookingRepository bookings = mock(BookingRepository.class);
        BookingNightRepository nights = mock(BookingNightRepository.class);
        PaymentRepository payments = mock(PaymentRepository.class);
        SurchargeRepository surcharges = mock(SurchargeRepository.class);
        SettingRepository settings = mock(SettingRepository.class);
        when(bookings.findByCode(booking.getCode())).thenReturn(Optional.of(booking));
        when(nights.findByBookingIdOrderByDateAsc(null)).thenReturn(List.of(night));
        when(payments.findByBookingIdOrderByRecordedAtAsc(null)).thenReturn(List.of(
            new Payment(booking, PaymentType.DEPOSIT, 240_000, PaymentMethod.CASH, null, staff,
                LocalDateTime.of(2026, 11, 1, 10, 0)),
            new Payment(booking, PaymentType.EXTRA_PAYMENT, 570_000, PaymentMethod.CASH, null, staff,
                LocalDateTime.of(2026, 11, 2, 10, 0))));
        when(surcharges.findByBookingIdOrderByRecordedAtAsc(null)).thenReturn(List.of(
            new Surcharge(booking, "Phụ phí", 10_000, staff, LocalDateTime.of(2026, 11, 2, 10, 0))));
        when(settings.findByKey("hotel.name")).thenReturn(Optional.of(new Setting("hotel.name", "StayBook")));
        when(settings.findByKey("hotel.address")).thenReturn(Optional.of(new Setting("hotel.address", "Địa chỉ")));
        when(settings.findByKey("hotel.phone")).thenReturn(Optional.of(new Setting("hotel.phone", "0900000000")));
        InvoiceService service = service(bookings, nights, payments, surcharges, settings);

        InvoiceService.Invoice invoice = service.load(booking.getCode(), staff);

        assertEquals("StayBook", invoice.hotelName());
        assertEquals(List.of(night), invoice.nights());
        assertEquals(10_000, invoice.surchargeTotal());
        assertEquals(810_000, invoice.total());
        assertEquals(240_000, invoice.deposit());
        assertEquals(570_000, invoice.additionalPayments());
        assertEquals(0, invoice.remaining());
    }

    private InvoiceService service(BookingRepository bookings, BookingNightRepository nights,
            PaymentRepository payments, SurchargeRepository surcharges, SettingRepository settings) {
        return new InvoiceService(bookings, nights, payments, surcharges, settings);
    }

    private Booking booking(BookingStatus status) {
        RoomType type = new RoomType("Deluxe", 2, 800_000, com.staybook.staybook.room.RoomTypeStatus.ACTIVE);
        return new Booking("BK-INVOICE-1", "Khách", "0900000000", type, mock(Room.class),
            LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2), 800_000, 240_000,
            status, BookingSource.STAFF_ASSISTED, LocalDateTime.of(2026, 10, 1, 10, 0));
    }

    private User staff() {
        return new User("Lễ tân", "staff@example.test", "0900000000", "hash", Role.STAFF,
            UserStatus.ACTIVE, LocalDateTime.of(2026, 1, 1, 0, 0));
    }
}
