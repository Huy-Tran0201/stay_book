package com.staybook.staybook.report;

import com.staybook.staybook.booking.Booking;
import com.staybook.staybook.booking.BookingRepository;
import com.staybook.staybook.booking.BookingSource;
import com.staybook.staybook.booking.BookingStatus;
import com.staybook.staybook.common.exception.BusinessException;
import com.staybook.staybook.payment.Payment;
import com.staybook.staybook.payment.PaymentMethod;
import com.staybook.staybook.payment.PaymentRepository;
import com.staybook.staybook.payment.PaymentType;
import com.staybook.staybook.review.ReviewForm;
import com.staybook.staybook.review.ReviewService;
import com.staybook.staybook.room.Room;
import com.staybook.staybook.room.RoomRepository;
import com.staybook.staybook.room.RoomStatus;
import com.staybook.staybook.room.RoomType;
import com.staybook.staybook.room.RoomTypeRepository;
import com.staybook.staybook.room.RoomTypeStatus;
import com.staybook.staybook.user.Role;
import com.staybook.staybook.user.User;
import com.staybook.staybook.user.UserRepository;
import com.staybook.staybook.user.UserStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
@WithMockUser(username = "reports-admin@staybook.local", roles = "ADMIN")
class AdminReportsAndReviewsTest {
    private static final LocalDate REPORT_DATE = LocalDate.of(2037, 5, 14);

    @Autowired private ReportService reportService;
    @Autowired private ReviewService reviewService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private RoomTypeRepository roomTypeRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MockMvc mockMvc;

    private User admin;
    private User guest;
    private RoomType roomType;
    private List<Room> rooms;

    @BeforeEach
    void setUp() {
        admin = userRepository.save(new User("Admin Test", "reports-admin@staybook.local",
            "0900000001", "hash", Role.ADMIN, UserStatus.ACTIVE, LocalDateTime.of(2037, 1, 1, 0, 0)));
        guest = userRepository.save(new User("Guest Test", "reviews-guest@staybook.local",
            "0900000002", "hash", Role.GUEST, UserStatus.ACTIVE, LocalDateTime.of(2037, 1, 1, 0, 0)));
        roomType = roomTypeRepository.save(new RoomType("Report and review test", 2,
            100_000L, RoomTypeStatus.ACTIVE));
        rooms = new ArrayList<>();
        for (int index = 1; index <= 10; index++) {
            rooms.add(roomRepository.save(new Room("RR" + index, 1, roomType, RoomStatus.ACTIVE)));
        }
    }

    @Test
    void reportsFortyPercentOccupancyAndLedgerRevenue() {
        for (int index = 0; index < 4; index++) {
            Booking booking = createBooking("REPORT-" + index, rooms.get(index),
                BookingStatus.CONFIRMED, BookingSource.GUEST_ONLINE);
            if (index == 0) {
                LocalDateTime recordedAt = REPORT_DATE.atTime(9, 0);
                paymentRepository.save(new Payment(booking, PaymentType.DEPOSIT, 100_000,
                    PaymentMethod.BANK_TRANSFER, "", admin, recordedAt));
                paymentRepository.save(new Payment(booking, PaymentType.EXTRA_PAYMENT, 50_000,
                    PaymentMethod.CASH, "", admin, recordedAt));
                paymentRepository.save(new Payment(booking, PaymentType.ADJUSTMENT, 1_000,
                    PaymentMethod.CASH, "", admin, recordedAt));
                paymentRepository.save(new Payment(booking, PaymentType.REFUND, 20_000,
                    PaymentMethod.CASH, "", admin, recordedAt));
            }
        }

        ReportSummary report = reportService.generate(REPORT_DATE, REPORT_DATE, admin);

        assertEquals(10, report.dailyMetrics().getFirst().availableRooms());
        assertEquals(4, report.dailyMetrics().getFirst().occupiedRooms());
        assertEquals("40.0", report.dailyMetrics().getFirst().occupancyPercent().toPlainString());
        assertEquals(131_000, report.dailyMetrics().getFirst().revenue());
        assertEquals(131_000, report.monthlyMetrics().getFirst().revenue());
        assertEquals(4, report.totalBookings());
        assertEquals(4, report.guestOnlineCount());
        assertEquals(366, reportService.generate(REPORT_DATE, REPORT_DATE.plusDays(365), admin)
            .dailyMetrics().size());
        assertThrows(BusinessException.class,
            () -> reportService.generate(REPORT_DATE, REPORT_DATE.plusDays(366), admin));
    }

    @Test
    void reviewsCanOnlyBeSubmittedOnceAfterCheckoutAndRenderAsText() throws Exception {
        Booking booking = createBooking("REVIEW-READY", rooms.get(0),
            BookingStatus.CONFIRMED, BookingSource.GUEST_ONLINE);
        ReviewForm form = new ReviewForm();
        form.setStars(5);
        form.setComment("<script>alert(1)</script>");

        assertThrows(BusinessException.class, () -> reviewService.submit(booking.getCode(), guest, form));
        booking.changeStatus(BookingStatus.CHECKED_OUT);
        mockMvc.perform(post("/my-bookings/{code}/review", booking.getCode())
                .with(user(guest.getEmail()).roles("GUEST"))
                .with(csrf())
                .param("stars", "5")
                .param("comment", form.getComment()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/my-bookings/" + booking.getCode() + "?reviewed"));
        assertThrows(BusinessException.class, () -> reviewService.submit(booking.getCode(), guest, form));

        mockMvc.perform(get("/room-types/{id}", roomType.getId()))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString(
                "&lt;script&gt;alert(1)&lt;/script&gt;")))
            .andExpect(content().string(org.hamcrest.Matchers.not(
                org.hamcrest.Matchers.containsString("<script>alert(1)</script>"))));
        mockMvc.perform(get("/webjars/chart.js/4.4.7/dist/chart.umd.js"))
            .andExpect(status().isOk());

        var review = reviewService.findForBooking(booking.getId());
        mockMvc.perform(post("/admin/reviews/{id}/visibility", review.getId())
                .with(user(admin.getEmail()).roles("ADMIN"))
                .with(csrf())
                .param("hidden", "true"))
            .andExpect(status().is3xxRedirection());
        assertNull(reviewService.averageVisibleStars(roomType.getId()));
        mockMvc.perform(post("/admin/reviews/{id}/visibility", review.getId())
                .with(user(admin.getEmail()).roles("ADMIN"))
                .with(csrf())
                .param("hidden", "false"))
            .andExpect(status().is3xxRedirection());
        assertEquals(5.0, reviewService.averageVisibleStars(roomType.getId()));
    }

    @Test
    void adminReportsPageRendersForSelectedDates() throws Exception {
        for (int index = 0; index < 4; index++) {
            createBooking("PAGE-" + index, rooms.get(index),
                BookingStatus.CONFIRMED, BookingSource.GUEST_ONLINE);
        }
        mockMvc.perform(get("/admin/reports")
                .param("from", REPORT_DATE.toString())
                .param("to", REPORT_DATE.toString()))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Công suất phòng theo ngày")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("40.0%")));
    }

    private Booking createBooking(String code, Room room, BookingStatus status, BookingSource source) {
        Booking booking = new Booking(code, guest.getFullName(), guest.getPhone(), roomType, room,
            REPORT_DATE, REPORT_DATE.plusDays(1), 100_000L, 30_000L, status, source,
            LocalDateTime.of(2037, 1, 1, 0, 0));
        booking.setUser(guest);
        booking.setGuestCount(1);
        return bookingRepository.save(booking);
    }
}
